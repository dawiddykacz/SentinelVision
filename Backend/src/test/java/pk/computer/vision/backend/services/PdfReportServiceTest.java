package pk.computer.vision.backend.services;

import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pk.computer.vision.backend.dto.PdfReportRequest;
import pk.computer.vision.backend.repositories.AnomalyEventRepository;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PdfReportServiceTest {

    @Mock
    private AnomalyEventRepository eventRepository;

    @InjectMocks
    private PdfReportService pdfReportService;

    @Mock
    private HttpServletResponse response;

    private MockServletOutputStream mockOutputStream;

    @BeforeEach
    void setUp() throws IOException {
        mockOutputStream = new MockServletOutputStream();
        when(response.getOutputStream()).thenReturn(mockOutputStream);
    }

    @Test
    void shouldGeneratePdfSuccessfullyWithoutCharts() throws Exception {
        PdfReportRequest request = new PdfReportRequest();

        when(eventRepository.findAll()).thenReturn(Collections.emptyList());

        assertDoesNotThrow(() -> pdfReportService.exportToPdf(request, response));

        verify(response, times(1)).getOutputStream();
        verify(eventRepository, times(1)).findAll();

        assertTrue(mockOutputStream.getBytes().length > 0);
    }

    @Test
    void shouldGeneratePdfSuccessfullyWithCharts() throws Exception {
        PdfReportRequest request = new PdfReportRequest();

        String dummyBase64Image = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=";

        request.setTrendsChart(dummyBase64Image);
        request.setMonthlyChart(dummyBase64Image);
        request.setYearlyChart(dummyBase64Image);
        request.setStatusChart(dummyBase64Image);
        request.setTypeChart(dummyBase64Image);

        when(eventRepository.findAll()).thenReturn(Collections.emptyList());

        assertDoesNotThrow(() -> pdfReportService.exportToPdf(request, response));

        verify(response, times(1)).getOutputStream();
        verify(eventRepository, times(1)).findAll();

        assertTrue(mockOutputStream.getBytes().length > 1000);
    }

    private static class MockServletOutputStream extends ServletOutputStream {
        private final ByteArrayOutputStream baos = new ByteArrayOutputStream();

        @Override
        public void write(int b) {
            baos.write(b);
        }

        @Override
        public void write(byte[] b, int off, int len) {
            baos.write(b, off, len);
        }

        @Override
        public boolean isReady() {
            return true;
        }

        @Override
        public void setWriteListener(WriteListener writeListener) {
        }

        public byte[] getBytes() {
            return baos.toByteArray();
        }
    }
}