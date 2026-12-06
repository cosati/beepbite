package com.beepbite.product;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class BarcodeAttributeConverter implements AttributeConverter<Barcode, String> {
    @Override
    public String convertToDatabaseColumn(Barcode barcode) {
        return barcode == null ? null : barcode.value();
    }

    @Override
    public Barcode convertToEntityAttribute(String value) {
        return value == null ? null : Barcode.parse(value);
    }
}