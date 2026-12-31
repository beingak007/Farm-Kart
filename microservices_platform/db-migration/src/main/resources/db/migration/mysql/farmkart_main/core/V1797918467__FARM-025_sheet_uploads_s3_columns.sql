-- SheetUpload entity gained S3 storage + error columns never added by migration.
ALTER TABLE sheet_uploads
    ADD COLUMN s3_key        VARCHAR(1000) NULL,
    ADD COLUMN s3_url        VARCHAR(2000) NULL,
    ADD COLUMN error_message VARCHAR(1000) NULL;
