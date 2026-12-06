ALTER TABLE product
    ALTER COLUMN base_unit TYPE VARCHAR(16);

UPDATE product
SET base_unit = CASE base_unit
    WHEN 'g' THEN 'GRAM'
    WHEN 'ml' THEN 'MILLILITER'
    ELSE base_unit
END;

ALTER TABLE product
    ADD CONSTRAINT product_base_unit_check
    CHECK (base_unit IN ('GRAM', 'MILLILITER'));