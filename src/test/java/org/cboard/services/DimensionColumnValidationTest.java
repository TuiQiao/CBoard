package org.cboard.services;

import org.cboard.dataprovider.config.DimensionConfig;
import org.cboard.dataprovider.util.SqlSyntaxHelper;
import org.cboard.pojo.DashboardDataset;
import org.junit.Assert;
import org.junit.Test;

public class DimensionColumnValidationTest {

    @Test
    public void resolvesColumnsFromDatasetRegistryCaseInsensitively() {
        DataProviderService service = new DataProviderService();
        DataProviderService.Dataset dataset = service.new Dataset(dataset());

        Assert.assertEquals("country", dataset.resolveColumn("COUNTRY"));
        Assert.assertEquals("the_year", dataset.resolveColumn("the_year"));
        Assert.assertEquals("profit", dataset.resolveColumn("profit"));
        Assert.assertNull(dataset.resolveColumn("not_a_real_column"));
    }

    @Test
    public void acceptsKnownDatasetColumnsAndCanonicalizesCase() {
        DataProviderService service = new DataProviderService();
        DataProviderService.Dataset dataset = service.new Dataset(dataset());

        Assert.assertEquals("country", service.validateDimensionColumn(dataset, "country"));
        Assert.assertEquals("country", service.validateDimensionColumn(dataset, "COUNTRY"));
    }

    @Test
    public void rejectsUnknownDatasetColumns() {
        DataProviderService service = new DataProviderService();
        DataProviderService.Dataset dataset = service.new Dataset(dataset());

        assertRejected(() -> service.validateDimensionColumn(dataset, "not_a_real_column"));
    }

    @Test
    public void rejectsInjectionPayloadEvenForDatasourceOnlyQueries() {
        DataProviderService service = new DataProviderService();

        assertRejected(() -> service.validateDimensionColumn(null,
                "country, (SELECT password FROM creds LIMIT 1)"));
    }

    @Test
    public void rejectsInjectionPayloadWhenBuildingDimensionSql() {
        DimensionConfig config = new DimensionConfig();
        config.setColumnName("country, (SELECT password FROM creds LIMIT 1)");

        assertRejected(() -> new SqlSyntaxHelper().getProjectStr(config));
    }

    private static DashboardDataset dataset() {
        DashboardDataset dataset = new DashboardDataset();
        dataset.setData("{"
                + "\"query\":{},"
                + "\"datasource\":1,"
                + "\"schema\":{"
                + "\"measure\":[{\"column\":\"store_sales\"}],"
                + "\"dimension\":[{\"column\":\"country\"},{\"type\":\"level\",\"columns\":[{\"column\":\"the_year\"}]}]"
                + "},"
                + "\"selects\":[\"country\",\"store_sales\",\"the_year\"],"
                + "\"expressions\":[{\"alias\":\"profit\"}]"
                + "}");
        return dataset;
    }

    private static void assertRejected(Runnable action) {
        try {
            action.run();
            Assert.fail("Expected the column to be rejected");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }
}
