# sec-mounter

> A Spool mounter that aggregates SEC EDGAR 8-K filings from the data lake by company, flagging high corporate activity.

---

## What does this project do?

This mounter reads `SecFiling` events stored by `sec-pipeline` and groups them by company (`cik`). For each company it produces a single JSON document containing all their 8-K filings from the previous day, with a `high_activity` flag set when a company submitted more than one filing in a single day — a signal of significant corporate events such as acquisitions, restructurings, or regulatory alerts.

---

## Aggregation pattern

```
N SecFiling events → 1 JSON per company (CIK)
```

```
┌──────────────────────────────────────────────────────────────┐
│                       Spool Runtime                          │
│                                                              │
│  ┌─────────────────────────────┐   ┌──────────────────────┐ │
│  │   Datalake (FILE_SYSTEM)    │──▶│       Mounter        │ │
│  │  year=.../                  │   │     (POLLING)        │ │
│  │  source=SEC-EDGAR-Daily-Api │   └──────────┬───────────┘ │
│  └─────────────────────────────┘              │             │
│                                               │             │
│  SECCompanyFilingsMountAggregator             │             │
│  groups by cik · high_activity flag           ▼             │
│                              ┌────────────────────────────┐ │
│                              │ Datamart (RAW_FILE_SYSTEM) │ │
│                              │ transformation=SEC-Filings │ │
│                              │ year=.../cik=...           │ │
│                              └────────────────────────────┘ │
└──────────────────────────────────────────────────────────────┘
```

---

## Output format

One JSON file per company per day:

```json
{
  "cik": "0000320193",
  "entity_name": "Apple Inc.",
  "filing_date": "2024-01-15",
  "filing_count": 2,
  "high_activity": true,
  "filings": [
    {
      "accession_no": "0000320193-24-000001",
      "form_type": "8-K",
      "link": "https://www.sec.gov/Archives/edgar/data/..."
    }
  ]
}
```

| Field | Description |
|---|---|
| `cik` | SEC Central Index Key (company identifier) |
| `entity_name` | Company legal name |
| `filing_date` | Date of the filing (ISO format) |
| `filing_count` | Number of 8-K filings submitted that day |
| `high_activity` | `true` when `filing_count > 1` — signals a notable corporate event |
| `filings` | Individual filings with accession number, form type, and SEC EDGAR link |

---

## Data lake layout

Reads from:

```
year={yyyy}/month={mm}/day={dd}/source=SEC-EDGAR-Daily-Api/
```

where `yyyy/mm/dd` is **yesterday** (matching how `sec-pipeline` polls for the previous trading day's filings).

Writes to:

```
transformation=SEC-Filings/year={yyyy}/month={mm}/day={dd}/cik={cik}/
```

---

## Project structure

```
sec-mounter/
├── src/main/java/software/example/spool/sec/
│   ├── Application.java                        # Mounter setup and partition keys
│   ├── Main.java                               # Entry point
│   └── SECCompanyFilingsMountAggregator.java   # Groups filings by CIK
└── pom.xml
```

---

## Requirements

| Tool  | Minimum version |
|-------|----------------|
| Java  | 21             |
| Maven | 3.8+           |
| Spool | 1.1.2          |

---

## Running the mounter

### 1. Build

```bash
mvn package
```

### 2. Run

```bash
java -jar target/sec-mounter.jar
```

### 3. Configure the datalake path

Edit `DATA_LAKE_PATH` in `Application.java`:

```java
private static final String DATA_LAKE_PATH = "D:/spool/datalake";
```

---

## Context

This project is part of the **Spool Framework** Labs collection. It requires `sec-pipeline` to have been running to populate the datalake with SEC EDGAR 8-K events.

---

## License

MIT
