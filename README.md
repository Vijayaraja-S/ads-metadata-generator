# ADS Metadata Extractor

Extracts metadata from a PostgreSQL datasource and generates structured
JSON files per schema, along with a PDF summary report.
---

## Requirements

| Requirement | Version  |
|-------------|----------|
| Java        | 17+      |
| PostgreSQL  | 10+      |
| OS          | Linux / macOS / Windows |

---

## Delivery Package Structure

```aiignore
ads-metadata-extractor/
├──build/libs/ads-metadata-extractor-1.0.0.jar   ← executable fat jar
├── run.sh                              ← Linux/Mac launcher
├── run.bat                             ← Windows launcher
├── logback.xml                         ← logging configuration
├── sample-input.json                   ← input template
└── README.md
```
---

## Quick Start

### Linux / macOS
```bash
# make script executable (first time only)
chmod +x run.sh

# run
./run.sh /path/to/your/sample-input.json
```

### Windows
```batch
run.bat C:\path\to\your\input.json
```

---

## Input File Reference

| Field | Type | Required | Default | Description |
|-------|------|----------|---------|-------------|
| `connectionDetails.host` | string | ✅ | `localhost` | PostgreSQL host |
| `connectionDetails.port` | int | ✅ | `5432` | PostgreSQL port |
| `connectionDetails.database` | string | ✅ | — | Database name |
| `connectionDetails.username` | string | ✅ | — | DB username |
| `connectionDetails.password` | string | ✅ | — | DB password |
| `datasourceId` | string | ✅ | — | Unique ID of the datasource in ADS |
| `outputDirectory` | string | ✅ | — | Absolute path to write output files |
| `perMetadataFileSize` | int | ❌ | `5` | Max metadata file size in MB before rotation |
| `metadataScope` | enum | ❌ | `ALL_SCHEMAS` | See scope values below |
| `schemas` | string[] | conditional | `[]` | Required if scope is `SELECTED_SCHEMAS` |
| `schemaTablesMap` | map | conditional | `{}` | Required if scope is `SELECTED_SCHEMAS_AND_TABLES` |
 

### `metadataScope` Values

| Value | Behavior |
|-------|----------|
| `ALL_SCHEMAS` | Extracts all schemas from the datasource |
| `SELECTED_SCHEMAS` | Extracts only schemas listed in `schemas` array |
| `SELECTED_SCHEMAS_AND_TABLES` | Extracts specific tables per schema from `schemaTablesMap` |

### Scope Examples

**ALL_SCHEMAS:**
```json
{
  "metadataScope": "ALL_SCHEMAS",
  "schemas": [],
  "schemaTablesMap": {}
}
```

**SELECTED_SCHEMAS:**
```json
{
  "metadataScope": "SELECTED_SCHEMAS",
  "schemas": ["public", "analytics", "finance"],
  "schemaTablesMap": {}
}
```

**SELECTED_SCHEMAS_AND_TABLES:**
```json
{
  "metadataScope": "SELECTED_SCHEMAS_AND_TABLES",
  "schemas": [],
  "schemaTablesMap": {
    "public": ["orders", "customers", "products"],
    "analytics": ["daily_summary"]
  }
}
```

---

## Output Structure
```aiignore
outputDirectory/
├── public/
│   ├── metadata_public_001.json
│   ├── metadata_public_002.json     ← created if file exceeds perMetadataFileSize
│   └── metadata_public_003.json
├── analytics/
│   └── metadata_analytics_001.json
└── metadata_report_20240101_120000.pdf   ← PDF summary report
```


### Metadata JSON Structure
```json
{
  "metadata": {
    "applicationProperties": {
      "system": "PEOPLESOFT",
      "subSystem": ["FINANCE"],
      "version": "1.0",
      "cannedReports": ["C1"]
    },
    "schemas": [
      {
        "name": "PUBLIC",
        "sourceName": "public",
        "sourceDatabaseName": "my_db",
        "description": "",
        "tableCount": 10,
        "fileIndex": 1,
        "tables": [
          {
            "name": "ORDERS",
            "sourceName": "orders",
            "recordCount": 50000,
            "columnCount": 12,
            "columns": [ ... ],
            "relationship": [ ... ]
          }
        ]
      }
    ]
  }
}
```

---

## Exit Codes

| Code | Meaning |
|------|---------|
| `0` | Success — all schemas extracted |
| `1` | Partial failure — some tables failed, check report |
| `2` | Fatal failure — extraction could not complete |

---

## JVM Options (tunable in run.sh / run.bat)

| Option | Default | Description |
|--------|---------|-------------|
| `-Xms` | `512m` | Initial heap size |
| `-Xmx` | `2g` | Maximum heap — increase for large datasources |
| `-XX:+UseG1GC` | enabled | GC tuned for large metadata sets |

For very large datasources (500K+ tables), increase heap:
```bash
# edit run.sh
-Xmx4g
```
 

 

