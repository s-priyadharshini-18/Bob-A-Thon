-- Flyway migration script to rename phone column to mobile_number
-- This migration demonstrates a schema change that may cause mismatches with Java entity mappings

ALTER TABLE users RENAME COLUMN phone TO mobile_number;

-- Made with Bob
