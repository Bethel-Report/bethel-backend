ALTER TABLE report_generation_outbox
    ADD COLUMN recipient_email VARCHAR(320);

UPDATE report_generation_outbox outbox
SET recipient_email = users.email
FROM report_generation_requests requests
JOIN users ON users.id = requests.requester_id
WHERE requests.id = outbox.generation_request_id;

ALTER TABLE report_generation_outbox
    ALTER COLUMN recipient_email SET NOT NULL;
