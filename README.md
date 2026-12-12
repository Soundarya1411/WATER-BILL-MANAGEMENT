# Water Bill Management System (AquaLedger)

Full-stack Water Bill Management System built with **HTML5 / CSS3 / Vanilla JS**, **Java (`com.sun.net.httpserver.HttpServer`) + JDBC**, **MySQL**, strict **OOP domain modeling**, and a custom **`HashTable<K, V>`** data structure implemented from scratch.

---

## Project Structure

```text
water-bill-management-system/
├── config/
│   └── db.properties                  # Optional external DB config override
├── database/
│   └── schema.sql                     # MySQL schema (water_bill_db) + sample seed data
├── frontend/
│   ├── index.html                     # Single-page dashboard UI
│   ├── style.css                      # Responsive modern styling
│   └── script.js                      # Vanilla JS API integration & DOM logic
├── lib/
│   └── README.txt                     # Place mysql-connector-j-*.jar here
└── src/
    └── com/waterbill/
        ├── WaterBillServer.java       # Embedded HttpServer (REST API + static files)
        ├── config/
        │   └── DatabaseConfig.java    # DB credentials & port constants
        ├── ds/
        │   └── HashTable.java         # Custom generic HashTable<K, V> (separate chaining)
        ├── model/
        │   ├── Connection.java        # Abstract Connection base class
        │   ├── DomesticConnection.java
        │   ├── CommercialConnection.java
        │   ├── ConnectionFactory.java
        │   ├── Reading.java
        │   ├── SlabCharge.java
        │   ├── Bill.java
        │   └── Payment.java
        ├── dao/
        │   ├── DatabaseManager.java
        │   ├── ConnectionDAO.java
        │   ├── ReadingDAO.java
        │   ├── BillDAO.java
        │   └── PaymentDAO.java
        ├── service/
        │   └── WaterBillService.java  # Business logic + HashTable O(1) caches
        └── util/
            └── JsonUtil.java          # Zero-dependency JSON parser & serializer
```

---

## 1. Database Setup (MySQL Workbench)

1. Open **MySQL Workbench** and connect to your local MySQL server (`localhost:3306`).
2. Open `database/schema.sql` (`File -> Open SQL Script...`).
3. Execute the entire script (`⚡` lightning icon). This creates:
   - Database `water_bill_db`
   - Tables: `connections`, `readings`, `bills`, `payments`
   - Sample seed data (8 connections, 8 readings, 8 bills, 4 payments)

---

## 2. Configure MySQL Credentials

Open `src/com/waterbill/config/DatabaseConfig.java` and replace `YOUR_MYSQL_PASSWORD` with your MySQL `root` password:

```java
public static final String DB_HOST = "localhost";
public static final int DB_PORT = 3306;
public static final String DB_NAME = "water_bill_db";
public static final String DB_USER = "root";
public static final String DB_PASSWORD = "YOUR_MYSQL_PASSWORD";
```

Alternatively, you can leave `DatabaseConfig.java` untouched and set an environment variable (`WATERBILL_DB_PASS`) or edit `config/db.properties`.

---

## 3. Add MySQL Connector/J Driver

1. Download **MySQL Connector/J** (Platform Independent `.zip`) from https://dev.mysql.com/downloads/connector/j/
2. Extract `mysql-connector-j-x.x.x.jar` into the `lib/` folder (e.g., `lib/mysql-connector-j-9.2.0.jar`).

---

## 4. Compile & Run (Terminal Commands)

Navigate into the project directory first:

```powershell
cd "e:\resq band\water-bill-management-system"
```

### Windows PowerShell

```powershell
# 1. Create output directory for compiled .class files
New-Item -ItemType Directory -Force -Path out | Out-Null

# 2. Collect all Java source files (quoted to handle spaces in paths) and compile
Get-ChildItem -Path src -Recurse -Filter *.java | ForEach-Object { '"' + $_.FullName.Replace('\', '/') + '"' } | Out-File -Encoding ascii sources.txt
javac -d out "@sources.txt"

# 3. Run the server with MySQL Connector/J on the classpath
java -cp "out;lib/*" com.waterbill.WaterBillServer
```

### Windows CMD

```cmd
mkdir out
dir /s /B src\*.java > sources.txt
javac -d out @sources.txt
java -cp "out;lib/*" com.waterbill.WaterBillServer
```

### macOS / Linux (bash)

```bash
mkdir -p out
find src -name "*.java" > sources.txt
javac -d out @sources.txt
java -cp "out:lib/*" com.waterbill.WaterBillServer
```

Once started, open your browser to:

**http://localhost:8080**

---

## 5. OOP & Data Structures Highlights

- **Polymorphism & Inheritance (`Connection` hierarchy)**:
  - `Connection` (abstract) defines `calculateSlabBreakdown(int units)` and `calculateTotalBill(int units)`.
  - `DomesticConnection` (Fixed Rs. 50; slabs Rs. 4 / Rs. 7.50 / Rs. 12 / Rs. 18) and `CommercialConnection` (Fixed Rs. 200; slabs Rs. 10 / Rs. 16 / Rs. 24 / Rs. 32) override tariff rates polymorphically.
- **Custom `HashTable<K, V>` (`com.waterbill.ds.HashTable`)**:
  - Built from scratch using singly-linked list `Node<K, V>` buckets (separate chaining), Murmur-style bit-mixing `computeHash(K)`, `put()`, `get()`, `remove()`, and prime-capacity `resize()` at load factor `0.75`.
  - Indexes `Connection` and `Bill` records in memory for $O(1)$ ID lookup prior to querying MySQL, with live bucket chain & hit/miss inspection in the **Dashboard Overview**.
