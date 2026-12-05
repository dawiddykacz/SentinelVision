package pk.computer.vision.backend.controllers;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import pk.computer.vision.backend.services.PdfReportService;
import pk.computer.vision.backend.dto.PdfReportRequest;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/reports")
@CrossOrigin(origins = "*")
public class ReportController {

    @Autowired
    private PdfReportService pdfReportService;

    @PostMapping("/export/pdf")
    public void exportToPdf(@RequestBody PdfReportRequest request, HttpServletResponse response) {
        try {
            response.setContentType("application/pdf");
            String headerValue = "attachment; filename=Raport_SentinelVision_" + LocalDate.now() + ".pdf";
            response.setHeader("Content-Disposition", headerValue);

            pdfReportService.exportToPdf(request, response);
        } catch (Exception e) {
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        }
    }
}