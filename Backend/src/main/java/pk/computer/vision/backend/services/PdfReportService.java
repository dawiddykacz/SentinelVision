package pk.computer.vision.backend.services;

import com.lowagie.text.*;
import com.lowagie.text.pdf.*;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import jakarta.servlet.http.HttpServletResponse;
import pk.computer.vision.backend.dto.PdfReportRequest;
import pk.computer.vision.backend.models.AnomalyEvent;
import pk.computer.vision.backend.repositories.AnomalyEventRepository;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.Comparator;

@Service
public class PdfReportService {

    private final AnomalyEventRepository eventRepository;

    @Autowired
    public PdfReportService(AnomalyEventRepository eventRepository) {
        this.eventRepository = eventRepository;
    }

    public void exportToPdf(PdfReportRequest request, HttpServletResponse response) throws Exception {

        List<AnomalyEvent> allEvents = eventRepository.findAll();

        long countNew = allEvents.stream().filter(e -> "NEW".equals(e.getStatus())).count();
        long countAcc = allEvents.stream().filter(e -> "ACCEPTED".equals(e.getStatus())).count();
        long countRej = allEvents.stream().filter(e -> "REJECTED".equals(e.getStatus())).count();

        List<AnomalyEvent> acceptedEvents = allEvents.stream()
                .filter(e -> "ACCEPTED".equals(e.getStatus()))
                .sorted(Comparator.comparing(AnomalyEvent::getTimestamp).reversed())
                .collect(Collectors.toList());

        Document document = new Document(PageSize.A4);
        PdfWriter.getInstance(document, response.getOutputStream());
        document.open();

        Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, "Cp1250", true, 18);
        Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, "Cp1250", true, 12);
        Font normalFont = FontFactory.getFont(FontFactory.HELVETICA, "Cp1250", true, 11);

        Paragraph title = new Paragraph("Raport Monitoringu SentinelVision", titleFont);
        title.setAlignment(Element.ALIGN_CENTER);
        document.add(title);

        String date = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        Paragraph subtitle = new Paragraph("Wygenerowano: " + date, normalFont);
        subtitle.setAlignment(Element.ALIGN_CENTER);
        subtitle.setSpacingAfter(20);
        document.add(subtitle);

        PdfPTable statsTable = new PdfPTable(3);
        statsTable.setWidthPercentage(100);
        statsTable.setSpacingAfter(20);

        statsTable.addCell(createStatsCell("NOWE", String.valueOf(countNew), headerFont, normalFont));
        statsTable.addCell(createStatsCell("POTWIERDZONE", String.valueOf(countAcc), headerFont, normalFont));
        statsTable.addCell(createStatsCell("ODRZUCONE", String.valueOf(countRej), headerFont, normalFont));
        document.add(statsTable);

        addChartImage(document, request.getTrendsChart(), "Aktywnosc (Ostatnie 7 dni)", headerFont, true);
        addChartImage(document, request.getMonthlyChart(), "Aktywnosc (Ostatnie 12 m-cy)", headerFont, true);

        document.newPage();

        addChartImage(document, request.getYearlyChart(), "Aktywnosc (Ostatnie 5 lat)", headerFont, true);
        addChartImage(document, request.getStatusChart(), "Rozklad statusow", headerFont, false);
        addChartImage(document, request.getTypeChart(), "Najczestsze typy zagrozien", headerFont, true);

        document.newPage();

        Paragraph hotspotsTitle = new Paragraph("Najbardziej niebezpieczne kamery", headerFont);
        hotspotsTitle.setSpacingAfter(10);
        document.add(hotspotsTitle);

        PdfPTable hotspotsTable = new PdfPTable(2);
        hotspotsTable.setWidthPercentage(100);
        hotspotsTable.setWidths(new float[]{3f, 1f});

        if (acceptedEvents.isEmpty()) {
            PdfPCell emptyCell = new PdfPCell(new Phrase("Brak potwierdzonych incydentów.", normalFont));
            emptyCell.setColspan(2);
            emptyCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            hotspotsTable.addCell(emptyCell);
        } else {
            Map<String, Long> cameraCounts = acceptedEvents.stream()
                    .filter(e -> e.getCameraId() != null)
                    .collect(Collectors.groupingBy(AnomalyEvent::getCameraId, Collectors.counting()));

            List<Map.Entry<String, Long> > sortedCameras = cameraCounts.entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                    .collect(Collectors.toList());

            int index = 1;
            for (Map.Entry<String, Long> entry : sortedCameras) {
                String camName = entry.getKey().split("-")[0];

                PdfPCell nameCell = new PdfPCell(new Phrase(index + ". Kamera " + camName, normalFont));
                nameCell.setPaddingBottom(8f);
                hotspotsTable.addCell(nameCell);

                PdfPCell valCell = new PdfPCell(new Phrase(entry.getValue() + " zdarzeń", normalFont));
                valCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                valCell.setPaddingBottom(8f);
                hotspotsTable.addCell(valCell);
                index++;
            }
        }
        document.add(hotspotsTable);
        document.add(new Paragraph(" "));

        Paragraph historyTitle = new Paragraph("Ostatnie potwierdzone incydenty", headerFont);
        historyTitle.setSpacingAfter(10);
        document.add(historyTitle);

        PdfPTable historyTable = new PdfPTable(3);
        historyTable.setWidthPercentage(100);
        historyTable.setWidths(new float[]{2f, 2f, 1.5f});
        historyTable.addCell(new PdfPCell(new Phrase("Data i Czas", headerFont)));
        historyTable.addCell(new PdfPCell(new Phrase("Typ Zdarzenia", headerFont)));
        historyTable.addCell(new PdfPCell(new Phrase("Kamera", headerFont)));

        if (acceptedEvents.isEmpty()) {
            PdfPCell emptyCell = new PdfPCell(new Phrase("Brak potwierdzonych incydentów.", normalFont));
            emptyCell.setColspan(3);
            emptyCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            historyTable.addCell(emptyCell);
        } else {
            DateTimeFormatter dtf = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
            int count = 0;
            for (AnomalyEvent ev : acceptedEvents) {
                if (count >= 10) break;

                String timeStr = ev.getTimestamp() != null ? ev.getTimestamp().format(dtf) : "Brak daty";
                historyTable.addCell(new PdfPCell(new Phrase(timeStr, normalFont)));
                historyTable.addCell(new PdfPCell(new Phrase(ev.getEventType() != null ? ev.getEventType() : "-", normalFont)));

                String camStr = ev.getCameraId() != null ? ev.getCameraId().split("-")[0] : "-";
                historyTable.addCell(new PdfPCell(new Phrase(camStr, normalFont)));
                count++;
            }
        }

        document.add(historyTable);
        document.close();
    }

    private void addChartImage(Document document, String base64Data, String titleText, Font font, boolean fullWidth) throws Exception {
        if (base64Data != null && base64Data.contains(",")) {
            Paragraph title = new Paragraph(titleText, font);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingAfter(5);
            document.add(title);

            String base64Image = base64Data.substring(base64Data.indexOf(",") + 1);
            byte[] imageBytes = java.util.Base64.getDecoder().decode(base64Image);

            Image img = Image.getInstance(imageBytes);
            img.setAlignment(Element.ALIGN_CENTER);

            if (fullWidth) {
                float documentWidth = document.getPageSize().getWidth() - document.leftMargin() - document.rightMargin();
                float scale = (documentWidth / img.getWidth()) * 100;
                img.scalePercent(scale);
            } else {
                img.scaleToFit(250, 250);
            }

            img.setSpacingAfter(20f);
            document.add(img);
        }
    }

    private PdfPCell createStatsCell(String label, String value, Font headerFont, Font valueFont) {
        PdfPCell cell = new PdfPCell();
        cell.setPadding(10);
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        Paragraph pValue = new Paragraph(value, headerFont);
        pValue.setAlignment(Element.ALIGN_CENTER);
        Paragraph pLabel = new Paragraph(label, valueFont);
        pLabel.setAlignment(Element.ALIGN_CENTER);
        cell.addElement(pValue);
        cell.addElement(pLabel);
        return cell;
    }
}