ALTER TABLE report_generation_requests DROP CONSTRAINT IF EXISTS report_generation_requests_type_check;
UPDATE report_generation_requests SET type = 'FORMULARIOS' WHERE type = 'PUBLICACOES';
ALTER TABLE report_generation_requests ADD CONSTRAINT report_generation_requests_type_check CHECK (type IN ('FINANCEIRO', 'MEMBROS', 'FORMULARIOS'));
