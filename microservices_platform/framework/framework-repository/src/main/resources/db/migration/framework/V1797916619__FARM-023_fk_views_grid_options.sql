-- FrameworkView entity gained grid options that FARM-001 never created.
ALTER TABLE fk_views
    ADD COLUMN multi_select    BOOLEAN     NOT NULL DEFAULT FALSE,
    ADD COLUMN is_editable     BOOLEAN     NOT NULL DEFAULT FALSE,
    ADD COLUMN hide_headers    BOOLEAN     NOT NULL DEFAULT FALSE,
    ADD COLUMN row_height      INT         NOT NULL DEFAULT 40,
    ADD COLUMN page_limit      INT         NOT NULL DEFAULT 25,
    ADD COLUMN pagination_type VARCHAR(30) NOT NULL DEFAULT 'SERVER_SIDE';
