CREATE UNIQUE INDEX uq_active_exception_transaction_description
ON exceptions (transaction_id, description)
WHERE status IN ('OPEN', 'INVESTIGATING', 'PENDING_APPROVAL');