package com.example.camt;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CamtDom4jMapParserTest {

    @Test
    void parsesIndexedSemanticAndJoinedValues() throws Exception {
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <Document xmlns="urn:iso:std:iso:20022:tech:xsd:camt.053.001.02">
                  <BkToCstmrStmt>
                    <Stmt>
                      <Bal>
                        <Tp><CdOrPrtry><Cd>OPBD</Cd></CdOrPrtry></Tp>
                        <Amt Ccy="CNY">10000.00</Amt>
                        <Dt><Dt>2026-05-26</Dt></Dt>
                      </Bal>
                      <Bal>
                        <Tp><CdOrPrtry><Cd>CLBD</Cd></CdOrPrtry></Tp>
                        <Amt Ccy="CNY">12374.50</Amt>
                        <Dt><Dt>2026-05-26</Dt></Dt>
                      </Bal>
                      <Ntry>
                        <NtryDtls>
                          <TxDtls>
                            <RmtInf>
                              <Ustrd>Invoice INV-001</Ustrd>
                              <Ustrd>Payment received</Ustrd>
                            </RmtInf>
                            <RtrInf>
                              <AddtlRtrRsnInf>Line one</AddtlRtrRsnInf>
                              <AddtlRtrRsnInf>Line two</AddtlRtrRsnInf>
                            </RtrInf>
                          </TxDtls>
                        </NtryDtls>
                      </Ntry>
                    </Stmt>
                  </BkToCstmrStmt>
                </Document>
                """;

        CamtDom4jMapParser parser = CamtDom4jMapParser.defaultParser();
        Map<String, String> map = parser.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));

        assertEquals("10000.00", map.get("Document/BkToCstmrStmt/Stmt/Bal[OPBD]/Amt"));
        assertEquals("12374.50", map.get("Document/BkToCstmrStmt/Stmt/Bal[CLBD]/Amt"));
        assertEquals("CNY", map.get("Document/BkToCstmrStmt/Stmt/Bal[CLBD]/Amt/@Ccy"));
        assertEquals("12374.50", map.get("Document/BkToCstmrStmt/Stmt/Bal[2]/Amt"));

        assertEquals("Invoice INV-001", map.get("Document/BkToCstmrStmt/Stmt/Ntry/NtryDtls/TxDtls/RmtInf/Ustrd[1]"));
        assertEquals("Payment received", map.get("Document/BkToCstmrStmt/Stmt/Ntry/NtryDtls/TxDtls/RmtInf/Ustrd[2]"));
        assertEquals("Invoice INV-001 Payment received", map.get("Document/BkToCstmrStmt/Stmt/Ntry/NtryDtls/TxDtls/RmtInf/Ustrd"));
        assertEquals("2", map.get("Document/BkToCstmrStmt/Stmt/Ntry/NtryDtls/TxDtls/RmtInf/Ustrd#count"));

        assertEquals("Line one|Line two", map.get("Document/BkToCstmrStmt/Stmt/Ntry/NtryDtls/TxDtls/RtrInf/AddtlRtrRsnInf"));
    }
}
