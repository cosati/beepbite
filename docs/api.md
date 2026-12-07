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

HTTP 400 when the body is not valid JSON, the barcode is missing, has the wrong length, contains non-digits or has a wrong check digit, or `source` is missing or not one of the values above. HTTP 415 when the request is not sent as `application/json`.

## POST /api/scans/photo

Finds the barcode in an uploaded photo and scans it, exactly like `POST /api/scans` with `source` `PHOTO`.

### Request

`multipart/form-data` with one file field, `photo`:

```bash
curl -F photo=@barcode.jpg http://<pi-address>/api/scans/photo
```

Any format the Java image library reads works: JPEG, PNG, GIF and BMP. HEIC and CMYK JPEG are not supported, but phone browsers send JPEG when the page asks for an image. The backend:

1. refuses files above `beepbite.scans.photo-max-size` (default 10 MB) and images above 50 megapixels,
2. reads the image downscaled so its longest side is at most 1600 px (a full-size phone photo is never held in memory),
3. looks for an EAN-13, EAN-8 or UPC-A code, as uploaded and turned by a quarter turn (upside-down codes are found as well),
4. validates and normalizes the code like `POST /api/scans`, then runs the same lookup.

Tips for the user: fill the frame with the barcode, keep it flat, use good light.

### Response

The same body as `POST /api/scans`, with one more `result`:

| `result` | Meaning | `barcode` | `product` |
|---|---|---|---|
| `NO_BARCODE` | No valid EAN-13, EAN-8 or UPC-A code was found in the photo. Offer the typing field | null | null |

### Errors

- HTTP 400 when `photo` is missing or empty, or the file is not a readable image (or is above 50 megapixels).
- HTTP 413 when the file is larger than the size limit.
