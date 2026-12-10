package com.datatool.tableauservice.service;

import com.datatool.shared.dto.IntegrationResult;
import com.datatool.shared.storage.StorageContext;
import com.datatool.shared.storage.StorageService;
import com.datatool.tableauservice.config.TableauProperties;
import com.datatool.tableauservice.dto.TableauResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link TableauAdapter}. Mock mode is exercised directly; real
 * mode is exercised with a mocked {@link RestTemplate} returning realistic
 * Tableau REST XML responses (no live Tableau site).
 */
@ExtendWith(MockitoExtension.class)
class TableauAdapterTest {

    @Mock RestTemplate restTemplate;
    @Mock StorageService storageService;

    private static final String SIGNIN_XML =
            "<tsResponse><credentials token=\"TOKEN123\">"
            + "<site id=\"SITE-1\" contentUrl=\"myteam\"/><user id=\"U1\"/>"
            + "</credentials></tsResponse>";
    private static final String REFRESH_XML =
            "<tsResponse><job id=\"JOB-9\" mode=\"Asynchronous\" type=\"RefreshExtract\"/></tsResponse>";
    private static final String WORKBOOK_XML =
            "<tsResponse><workbook id=\"WB-1\" name=\"Sales\" contentUrl=\"Sales\">"
            + "<views><view id=\"V-1\" name=\"Sales by Region\" contentUrl=\"SalesbyRegion\"/>"
            + "<view id=\"V-2\" name=\"Product\" contentUrl=\"ProductPerformance\"/></views>"
            + "</workbook></tsResponse>";

    private TableauProperties mockProps() {
        TableauProperties p = new TableauProperties();
        p.setMock(true);
        return p;
    }

    private TableauProperties realProps() {
        TableauProperties p = new TableauProperties();
        p.setMock(false);
        p.setBaseUrl("https://10ay.online.tableau.com");
        p.setApiVersion("3.21");
        p.setContentUrl("myteam");
        p.setTokenName("pat-name");
        p.setTokenSecret("pat-secret");
        p.setWorkbookId("WB-1");
        p.setDatasourceId("DS-1");
        return p;
    }

    private void stubUpload() {
        when(storageService.upload(any(), anyString(), any(StorageContext.class)))
                .thenReturn(new StorageService.UploadResult("LOCAL", "/tmp/store/input.xlsx", 5L));
    }

    @Test
    void mockPushReturnsSimulatedResult() {
        TableauAdapter adapter = new TableauAdapter(mockProps(), restTemplate, storageService);
        IntegrationResult result = adapter.push("dj-1", "alice");

        assertThat(result.platform()).isEqualTo("tableau");
        assertThat(result.mock()).isTrue();
        assertThat(result.rawResponse()).contains("simulated");
    }

    @Test
    void mockPublishDashboardStoresInputAndReturnsCompletedWithoutUrl() {
        stubUpload();
        TableauAdapter adapter = new TableauAdapter(mockProps(), restTemplate, storageService);
        TableauResult result = adapter.publishDashboard(new byte[]{1, 2, 3}, "input.xlsx", "dj-1", "alice");

        assertThat(result.mock()).isTrue();
        assertThat(result.status()).isEqualTo("COMPLETED");
        assertThat(result.viewUrl()).isNull(); // mock mode: no real URL
        verify(storageService).upload(any(), eq("input.xlsx"), any(StorageContext.class));
    }

    @Test
    void mockRetrieveDashboardUrlIsNull() {
        stubUpload();
        TableauAdapter adapter = new TableauAdapter(mockProps(), restTemplate, storageService);
        adapter.publishDashboard(new byte[]{1}, "input.xlsx", "dj-1", "alice");
        assertThat(adapter.retrieveDashboardUrl("anything")).isNull();
    }

    @Test
    void realPublishDashboardSignsInRefreshesAndRetrievesUrl() {
        stubUpload();
        // signIn (POST) -> refresh (POST) -> workbook (GET), in call order.
        when(restTemplate.exchange(anyString(), any(HttpMethod.class), any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok(SIGNIN_XML),
                        ResponseEntity.ok(REFRESH_XML),
                        ResponseEntity.ok(WORKBOOK_XML));

        TableauAdapter adapter = new TableauAdapter(realProps(), restTemplate, storageService);
        TableauResult result = adapter.publishDashboard(new byte[]{1, 2, 3}, "input.xlsx", "dj-1", "alice");

        assertThat(result.mock()).isFalse();
        assertThat(result.status()).isEqualTo("COMPLETED");
        assertThat(result.datasourceId()).isEqualTo("DS-1");
        // URL built from the API-returned workbook/view contentUrls.
        assertThat(result.viewUrl())
                .isEqualTo("https://10ay.online.tableau.com/#/views/Sales/SalesbyRegion");
        assertThat(result.rawResponse()).contains("JOB-9").contains("viewUrl");
    }

    @Test
    void realPublishFailsWhenDatasourceNotConfigured() {
        stubUpload();
        TableauProperties p = realProps();
        p.setDatasourceId(null);
        TableauAdapter adapter = new TableauAdapter(p, restTemplate, storageService);
        TableauResult result = adapter.publishDashboard(new byte[]{1}, "input.xlsx", "dj-1", "alice");

        assertThat(result.status()).isEqualTo("FAILED");
        assertThat(result.detail()).contains("not configured");
    }

    @Test
    void realPublishFailsWhenSignInReturnsNoToken() {
        stubUpload();
        when(restTemplate.exchange(anyString(), any(HttpMethod.class), any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok("<tsResponse><credentials><site id=\"SITE-1\"/></credentials></tsResponse>"));
        TableauAdapter adapter = new TableauAdapter(realProps(), restTemplate, storageService);
        TableauResult result = adapter.publishDashboard(new byte[]{1}, "input.xlsx", "dj-1", "alice");

        assertThat(result.status()).isEqualTo("FAILED");
        assertThat(result.detail()).contains("token");
    }
}
