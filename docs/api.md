# API

The backend serves JSON under `/api`. There is no login: the app is for the home network only.

Conventions:
- Times are ISO-8601 instants in UTC, such as `2026-12-07T07:30:00Z`. Days (for example "today's entries") are counted in the zone set by `beepbite.timezone` (default `Europe/Warsaw`).
- Nutrients of a product are per 100 g (`GRAM`) or 100 ml (`MILLILITER`). Salt, water and the macros are in grams, calories in kcal. A missing nutrient is null.
- Errors use the HTTP status (400 invalid request, 404 not found, 409 conflict, 413 upload too large) and a JSON body whose `message` says why, for example `{"status": 400, "error": "Bad Request", "message": "name is required", "path": "/api/products"}`.

## POST /api/scans

Looks up a barcode. Every input path uses this endpoint: a typed code, a decoded photo, and later the USB reader and the camera. Lookup order is the local database, then the cache of unknown barcodes, then the configured providers (see `docs/development.md`). A product that a provider finds is saved locally.

This endpoint only looks the product up. To log what you ate, post an entry (`POST /api/entries`) with the returned product id.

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

## Products

### POST /api/products

Creates a product by hand, for example after a scan answered `NOT_FOUND`. It is saved with source `MANUAL` and marked user-edited, so provider data never overwrites it.

```json
{
  "name": "Cheese",
  "brand": "Dairy Farm",
  "barcode": "4006381333931",
  "baseUnit": "GRAM",
  "caloriesPer100": 350,
  "proteinPer100": 25,
  "fatPer100": 27,
  "carbohydratesPer100": 1.5,
  "saltPer100": 1.8,
  "waterPer100": null,
  "sugarsPer100": null,
  "saturatedFatPer100": null,
  "fiberPer100": null,
  "servingSize": 30,
  "units": [
    { "name": "slice", "amount": 20 },
    { "name": "block", "amount": 200 }
  ]
}
```

| Field | Required | Rules |
|---|---|---|
| `name` | yes | At most 255 characters, trimmed |
| `baseUnit` | yes | `GRAM` or `MILLILITER` |
| `brand` | no | At most 255 characters |
| `barcode` | no | Validated and normalized like `POST /api/scans`. A barcode that another product has gives 409. Creating the product also clears the barcode from the cache of unknown barcodes |
| `caloriesPer100` | no | 0 to 1000 |
| other nutrients | no | 0 to 100 for `GRAM`, 0 to 200 for `MILLILITER` (dense liquids such as syrup) |
| `servingSize` | no | In g or ml, above 0 and at most 100000 |
| `units` | no | Named portions in g or ml (rounded to 3 decimals, at least 0.001, at most 100000). Names are at most 100 characters and unique, ignoring case |

The product is marked `incomplete` when calories, protein, fat or carbohydrates are missing. The answer is HTTP 201 with the product, as below.

### GET /api/products/{id}

```json
{
  "id": 12,
  "barcode": "4006381333931",
  "name": "Cheese",
  "brand": "Dairy Farm",
  "source": "MANUAL",
  "baseUnit": "GRAM",
  "caloriesPer100": 350,
  "proteinPer100": 25,
  "fatPer100": 27,
  "carbohydratesPer100": 1.5,
  "saltPer100": 1.8,
  "waterPer100": null,
  "sugarsPer100": null,
  "saturatedFatPer100": null,
  "fiberPer100": null,
  "servingSize": 30,
  "incomplete": false,
  "userEdited": true,
  "units": [
    { "id": 31, "name": "slice", "amount": 20 },
    { "id": 32, "name": "block", "amount": 200 }
  ]
}
```

Units are sorted by amount. HTTP 404 for an unknown id.

### GET /api/products?query=&page=&size=

Lists products, newest first. With `query`, only products whose name, brand or barcode contains it, ignoring case (`%` and `_` are plain characters). The built-in water product is listed too, with `builtin` true.

```json
{
  "items": [
    {
      "id": 12,
      "barcode": "4006381333931",
      "name": "Cheese",
      "brand": "Dairy Farm",
      "source": "MANUAL",
      "baseUnit": "GRAM",
      "caloriesPer100": 350,
      "userEdited": true,
      "builtin": false
    }
  ],
  "page": 0,
  "size": 50,
  "hasMore": false
}
```

| Parameter | Rules |
|---|---|
| `query` | Optional, at most 100 characters, trimmed. Empty lists every product |
| `page` | From 0, default 0 |
| `size` | 1 to 50, default 50 |

`hasMore` is true when the next page has products. HTTP 400 for a parameter outside its range.

### PUT /api/products/{id}

Replaces a product's values and named units, and answers the product like `GET /api/products/{id}`. The product is marked `userEdited`, so provider lookups never overwrite it. Past entries change with it: their nutrients are computed from the product's current values.

```json
{
  "name": "Cheddar",
  "brand": "Dairy Farm",
  "caloriesPer100": 400,
  "proteinPer100": 25,
  "fatPer100": 33,
  "carbohydratesPer100": 1.3,
  "saltPer100": 1.8,
  "waterPer100": null,
  "sugarsPer100": null,
  "saturatedFatPer100": null,
  "fiberPer100": null,
  "servingSize": 30,
  "units": [
    { "id": 31, "name": "thin slice", "amount": 15 },
    { "name": "cube", "amount": 10 }
  ]
}
```

Every field is replaced: a missing or null nutrient becomes unknown. Name, brand, nutrients, serving size and unit names and amounts follow the rules of `POST /api/products`.

| Field | Rules |
|---|---|
| `baseUnit` | Optional. The base unit cannot change: a different one gives 400 |
| `barcode` | Ignored. The barcode is not changed here |
| `units` | The product's units after the change. A unit with the `id` of one of the product's units keeps it (it may be renamed or get a new amount). A unit without `id` is added. Units left out are removed. An `id` of another product's unit gives 400 |

When a unit gets a new amount, the entries that use it keep their quantity and their amount in g or ml is recomputed (2 slices of 15 g become 30 g). HTTP 400 when an entry would then be above 100000 g or ml.

- HTTP 404 for an unknown product.
- HTTP 409 for the built-in water product, which cannot be edited, and for removing a unit that entries use (change those entries first).

### GET /api/products/water

The built-in water product (source `BUILTIN`, per 100 ml: water 100, everything else 0) with the units `glass` (250 ml) and `bottle` (500 ml). Use it for the water quick-add buttons: post an entry with its `id` and the unit's `id`.

### GET /api/products/{id}/default-portion

The portion to offer for a new entry: the quantity and unit of the entry most recently added for this product (by when it was added, not by `consumedAt`), else one serving (`servingSize` in g or ml), else 100 g or ml.

```json
{ "quantity": 2, "unitId": 31, "unitName": "slice", "amount": 40.000 }
```

`unitId` and `unitName` are null when the quantity is in g or ml. `amount` is the portion in g or ml.

## Entries

An entry records that you ate or drank a product. Its nutrients are computed from the product's current data, so editing a product later changes its past entries too (see `docs/PROJECT_PLAN.md`, section 11).

### POST /api/entries

```json
{
  "productId": 12,
  "consumedAt": "2026-12-07T07:30:00Z",
  "quantity": 2,
  "unitId": 31,
  "mealLabel": "breakfast"
}
```

| Field | Required | Rules |
|---|---|---|
| `productId` | yes | An existing product |
| `consumedAt` | no | Default: now |
| `quantity` | no | Above 0 and at most 100000, 3 decimals. In g or ml without `unitId`, otherwise a number of units. Without `quantity`: one unit if `unitId` is given, else the default portion |
| `unitId` | no | One of the product's units. Null means g or ml |
| `mealLabel` | no | At most 50 characters, trimmed. Blank means none |

The portion in g or ml (`amount`) must be at most 100000. The answer is HTTP 201 with the entry:

```json
{
  "id": 7,
  "consumedAt": "2026-12-07T07:30:00Z",
  "product": { "id": 12, "name": "Cheese", "brand": "Dairy Farm", "baseUnit": "GRAM" },
  "quantity": 2.000,
  "unit": { "id": 31, "name": "slice", "amount": 20 },
  "amount": 40.000,
  "mealLabel": "breakfast",
  "nutrients": {
    "calories": 140.00,
    "protein": 10.00,
    "fat": 10.80,
    "carbohydrates": 0.60,
    "salt": 0.72,
    "water": null,
    "sugars": null,
    "saturatedFat": null,
    "fiber": null
  }
}
```

### GET /api/entries?date=2026-12-07

The entries of one day in the configured zone, oldest first. Without `date`, today. HTTP 400 for a date that is not `YYYY-MM-DD`.

### GET /api/entries/{id}

One entry. HTTP 404 for an unknown id.

### PUT /api/entries/{id}

Replaces the time, portion and meal label. `consumedAt` and `quantity` are required. `unitId` and `mealLabel` may be null (null clears them). The product cannot be changed: a different `productId` gives 400. Delete the entry and add a new one instead.

### DELETE /api/entries/{id}

HTTP 204. HTTP 404 for an unknown id.

## Targets

A target gives a nutrient an optional minimum and an optional maximum per day, for example protein min 120 g, salt max 5 g, calories 1800 to 2200 kcal. Release 1 has one set of daily targets. Weekday and date overrides, and weekly and monthly targets, come in release 2.

Nutrients are named `CALORIES` (kcal), `PROTEIN`, `FAT`, `CARBOHYDRATES`, `SALT`, `WATER`, `SUGARS`, `SATURATED_FAT` and `FIBER` (all in grams).

### GET /api/targets/daily

Every nutrient, in the order above. `min` and `max` are null where no bound is set.

```json
[
  { "nutrient": "CALORIES", "min": 1800.00, "max": 2200.00 },
  { "nutrient": "PROTEIN", "min": 120.00, "max": null },
  { "nutrient": "FAT", "min": null, "max": null }
]
```

### PUT /api/targets/daily/{nutrient}

Sets the daily target of one nutrient and answers it like a line above.

```json
{ "min": null, "max": 5 }
```

| Field | Rules |
|---|---|
| `min`, `max` | Optional. 0 to 100000, rounded to 2 decimals. `min` must not be above `max`. Both null (or missing) removes the target |

HTTP 400 for an unknown nutrient name or invalid bounds.

## Summary

### GET /api/summary/daily?date=2026-12-07

What was consumed on one day in the configured zone, against the daily targets. Without `date`, today. HTTP 400 for a date that is not `YYYY-MM-DD`. The totals are computed in SQL from the products' current data, like the entries.

```json
{
  "date": "2026-12-07",
  "timezone": "Europe/Warsaw",
  "entryCount": 3,
  "nutrients": [
    { "nutrient": "CALORIES", "consumed": 400.00, "min": 1800.00, "max": 2200.00, "status": "BELOW_MIN", "entriesWithoutValue": 0 },
    { "nutrient": "PROTEIN", "consumed": 20.00, "min": 120.00, "max": null, "status": "BELOW_MIN", "entriesWithoutValue": 0 },
    { "nutrient": "SALT", "consumed": 6.20, "min": null, "max": 5.00, "status": "ABOVE_MAX", "entriesWithoutValue": 0 },
    { "nutrient": "WATER", "consumed": 250.00, "min": null, "max": null, "status": "NO_TARGET", "entriesWithoutValue": 2 }
  ]
}
```

There is one line for every nutrient, in the order of `GET /api/targets/daily`, also on a day without entries (`consumed` is then 0).

`timezone` is the configured zone (`beepbite.timezone`) that days are counted in. Clients show and edit times in this zone, so an entry appears on the day the backend counts it.

| Field | Meaning |
|---|---|
| `consumed` | Sum over the day's entries of amount x value per 100 / 100, rounded to 2 decimals at the end. It can differ by a few hundredths from adding up the rounded `nutrients` of the entries |
| `min`, `max` | The daily target, null where no bound is set |
| `status` | `NO_TARGET`, `BELOW_MIN`, `IN_RANGE` or `ABOVE_MAX`. A value exactly at a bound is `IN_RANGE` |
| `entriesWithoutValue` | Entries whose product does not give this nutrient. They add nothing to `consumed`, so the total may be too low. Most scanned products give no water value, for example |
