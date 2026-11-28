package rag.retrieval;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Plain JDBC over pgvector. Vectors are passed as text literals and cast with {@code ::vector},
 * so no driver extension is needed.
 */
@Repository
public class ChunkRepository {

    public record NewChunk(UUID id, int index, String content, float[] embedding) {
    }

    public record DocumentRow(UUID id, String title, String contentType, int charCount, int chunkCount,
                              Instant createdAt) {
    }

    private final JdbcTemplate jdbc;

    public ChunkRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insertDocument(DocumentRow doc) {
        jdbc.update("""
                insert into document (id, title, content_type, char_count, chunk_count, created_at)
                values (?, ?, ?, ?, ?, ?)
                """, doc.id(), doc.title(), doc.contentType(), doc.charCount(), doc.chunkCount(),
                Timestamp.from(doc.createdAt()));
    }

    public void insertChunks(UUID documentId, List<NewChunk> chunks) {
        jdbc.batchUpdate("""
                        insert into chunk (id, document_id, chunk_index, content, embedding)
                        values (?, ?, ?, ?, ?::vector)
                        """,
                chunks, 100, (ps, c) -> {
                    ps.setObject(1, c.id());
                    ps.setObject(2, documentId);
                    ps.setInt(3, c.index());
                    ps.setString(4, c.content());
                    ps.setString(5, toVectorLiteral(c.embedding()));
                });
    }

    /** Nearest neighbours by cosine distance (served by the HNSW index). */
    public List<RetrievedChunk> vectorSearch(float[] queryEmbedding, int limit) {
        String vector = toVectorLiteral(queryEmbedding);
        return jdbc.query("""
                select c.id, c.document_id, d.title, c.chunk_index, c.content,
                       1 - (c.embedding <=> ?::vector) as similarity
                from chunk c join document d on d.id = c.document_id
                order by c.embedding <=> ?::vector
                limit ?
                """, CHUNK, vector, vector, limit);
    }

    /**
     * Postgres full-text search; catches exact terms (policy codes, names) that embeddings blur.
     * Terms are OR-ed (plainto_tsquery ANDs them) so a long natural-language question still matches,
     * and ts_rank_cd rewards chunks that contain more of the terms close together.
     */
    public List<RetrievedChunk> keywordSearch(String query, int limit) {
        return jdbc.query("""
                select c.id, c.document_id, d.title, c.chunk_index, c.content, 0.0 as similarity
                from chunk c
                join document d on d.id = c.document_id,
                     cast(replace(plainto_tsquery('english', ?)::text, '&', '|') as tsquery) q
                where c.tsv @@ q
                order by ts_rank_cd(c.tsv, q) desc
                limit ?
                """, CHUNK, query, limit);
    }

    public List<DocumentRow> listDocuments() {
        return jdbc.query("select * from document order by created_at desc", (rs, i) -> new DocumentRow(
                rs.getObject("id", UUID.class), rs.getString("title"), rs.getString("content_type"),
                rs.getInt("char_count"), rs.getInt("chunk_count"),
                rs.getTimestamp("created_at").toInstant()));
    }

    public boolean existsByTitle(String title) {
        Integer n = jdbc.queryForObject("select count(*) from document where title = ?", Integer.class, title);
        return n != null && n > 0;
    }

    public boolean deleteDocument(UUID id) {
        return jdbc.update("delete from document where id = ?", id) > 0;
    }

    static String toVectorLiteral(float[] v) {
        StringBuilder sb = new StringBuilder(v.length * 10).append('[');
        for (int i = 0; i < v.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(v[i]);
        }
        return sb.append(']').toString();
    }

    private static final RowMapper<RetrievedChunk> CHUNK = (rs, i) -> new RetrievedChunk(
            rs.getObject("id", UUID.class),
            rs.getObject("document_id", UUID.class),
            rs.getString("title"),
            rs.getInt("chunk_index"),
            rs.getString("content"),
            rs.getDouble("similarity"),
            0.0);
}
