# API

The backend serves JSON under `/api`. There is no login: the app is for the home network only.

## POST /api/scans

Looks up a barcode. Every input path uses this endpoint: a typed code, a decoded photo, and later the USB reader and the camera. Lookup order is the local database, then the cache of unknown barcodes, then the configured providers (see `docs/development.md`). A product that a provider finds is saved locally.

For now this endpoint only looks the product up. It does not log consumption yet.

### Request

```json
{
  "barcode": "4006381333931",
  "source": "MANUAL"
}
```

| Field | Required | Description |
|---|---|---|
| `barcode` | yes | EAN-13, EAN-8 or UPC-A digits. Surrounding spaces are ignored. The check digit must be valid. UPC-A (12 digits) is stored and answered as EAN-13 with a leading 0 |
| `source` | yes | `MANUAL` (typed), `PHOTO` (decoded upload), `USB` (barcode reader), `CAMERA` (Pi or live camera) |

### Response

HTTP 200 for every lookup outcome. The `result` field says what happened.

```json
{
  "result": "NEW",
  "barcode": "4006381333931",
  "product": {
    "id": 12,
    "name": "Oat drink",
    "brand": "Example Foods",
    "baseUnit": "MILLILITER",
    "caloriesPer100": 46.5,
    "proteinPer100": 1.2,
    "fatPer100": 1.5,
    "carbohydratesPer100": 6.7,
    "saltPer100": 1.0,
    "waterPer100": 89,
    "servingSize": null,
    "incomplete": false
  }
}
```

| `result` | Meaning | `product` |
|---|---|---|
| `KNOWN` | The product was already in the local database | set |
| `NEW` | A provider found it, and it is now saved locally | set |
| `NOT_FOUND` | At least one provider said it does not know the barcode, and none found it. Offer the manual product form | null |
| `ERROR` | Every provider that was asked failed (timeout, HTTP 429 or 5xx, an invalid response, a product with a different barcode, or an open circuit breaker). Nothing was saved. Try again later | null |

When one provider fails and another says "not found", the answer is `NOT_FOUND`, but the barcode is not cached as unknown, so the next scan asks the providers again.

`barcode` is always the normalized code. Nutrients are per 100 g (`GRAM`) or 100 ml (`MILLILITER`). Salt is in grams. Any nutrient can be null when the source did not give it, and `incomplete` is true when calories, protein, fat or carbohydrates are missing.

### Errors

HTTP 400 when the body is not valid JSON, the barcode is missing, has the wrong length, contains non-digits or has a wrong check digit, or `source` is missing or not one of the values above.
