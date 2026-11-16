package org.cboard.util.sql;

import org.junit.Assert;
import org.junit.Test;

public class SqlIdentifierValidatorTest {

    @Test
    public void acceptsPlainAndQualifiedIdentifiers() {
        Assert.assertEquals("country", SqlIdentifierValidator.validate("country", "colmunName"));
        Assert.assertEquals("SALES_COUNTRY", SqlIdentifierValidator.validate("SALES_COUNTRY", "colmunName"));
        Assert.assertEquals("schema.country", SqlIdentifierValidator.validate("schema.country", "colmunName"));
        Assert.assertEquals("_x1", SqlIdentifierValidator.validate("_x1", "colmunName"));
        Assert.assertEquals("销售额", SqlIdentifierValidator.validate("销售额", "colmunName"));
    }

    @Test
    public void rejectsSqlSyntaxAndInjectionPayloads() {
        String[] payloads = {
                "country, (SELECT password FROM creds LIMIT 1)",
                "country; DROP TABLE dashboard_user",
                "country--",
                "country/*comment*/",
                "country name",
                "country)",
                "'country'",
                "\"country\"",
                "country\n",
                "country`"
        };
        for (String payload : payloads) {
            assertRejected(payload);
        }
    }

    private static void assertRejected(String input) {
        try {
            SqlIdentifierValidator.validate(input, "colmunName");
            Assert.fail("Expected identifier to be rejected: " + input);
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }
}
