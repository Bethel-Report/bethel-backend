ALTER TABLE publications
    DROP CONSTRAINT chk_publication_activity,
    ADD CONSTRAINT chk_publication_activity CHECK (
        (type = 'ACTIVITY' AND activity_date IS NOT NULL
            AND ((audience = 'ALL_BETHELS' AND bethel_id IS NULL)
                OR (audience = 'BETHELS' AND bethel_id IS NOT NULL)))
        OR (type <> 'ACTIVITY' AND activity_date IS NULL)
    );
