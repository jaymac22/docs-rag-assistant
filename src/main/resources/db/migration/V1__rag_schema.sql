create extension if not exists vector;

create table document (
    id           uuid primary key,
    title        varchar(255) not null,
    content_type varchar(100) not null,
    char_count   integer      not null,
    chunk_count  integer      not null,
    created_at   timestamptz  not null
);

create table chunk (
    id          uuid primary key,
    document_id uuid    not null references document (id) on delete cascade,
    chunk_index integer not null,
    content     text    not null,
    -- all-MiniLM-L6-v2 produces 384-dimensional embeddings
    embedding   vector(384) not null,
    -- full-text index for the keyword half of hybrid search
    tsv         tsvector generated always as (to_tsvector('english', content)) stored
);

create index chunk_embedding_hnsw_idx on chunk using hnsw (embedding vector_cosine_ops);
create index chunk_tsv_idx on chunk using gin (tsv);
create index chunk_document_idx on chunk (document_id, chunk_index);
