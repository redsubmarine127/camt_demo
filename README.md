# CAMT dom4j Map Parser

Java/dom4j parser for CAMT XML messages. It converts XML into a `Map<String, String>` and adds stable keys for common CAMT edge cases:

- indexed loop paths, such as `Bal[1]` and `Bal[2]`
- semantic loop paths, such as `Bal[OPBD]` and `Bal[CLBD]`
- repeated text fields, such as `Ustrd[1]`, `Ustrd[2]`, and joined `Ustrd`
- XML attributes, such as `Amt/@Ccy`

## Example

```java
CamtDom4jMapParser parser = CamtDom4jMapParser.defaultParser();
Map<String, String> map = parser.parse(inputStream);

String closingBalance = map.get("Document/BkToCstmrStmt/Stmt/Bal[CLBD]/Amt");
String firstRemark = map.get("Document/BkToCstmrStmt/Stmt/Ntry/NtryDtls/TxDtls/RmtInf/Ustrd[1]");
String allRemarks = map.get("Document/BkToCstmrStmt/Stmt/Ntry/NtryDtls/TxDtls/RmtInf/Ustrd");
```

## Test

```bash
mvn test
```
