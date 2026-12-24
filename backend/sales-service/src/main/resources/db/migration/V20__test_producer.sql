ALTER TABLE verifactu_settings ADD COLUMN test_issuer_as_producer boolean NOT NULL DEFAULT false,
    ADD CONSTRAINT producer_override_test_only CHECK (NOT test_issuer_as_producer OR environment='TEST');
