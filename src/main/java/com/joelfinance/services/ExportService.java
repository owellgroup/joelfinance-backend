package com.joelfinance.services;

import com.joelfinance.dto.Contracts.ReportTable;
import com.joelfinance.exceptions.ApiException;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@Service
public class ExportService {
    public record FilePayload(byte[] bytes, String filename, MediaType mediaType) {
    }

    public FilePayload export(ReportTable table, String format) {
        String safe = table.title().toLowerCase().replaceAll("[^a-z0-9]+", "-");
        return switch (format == null ? "csv" : format.toLowerCase()) {
            case "xlsx", "excel" -> new FilePayload(xlsx(table), safe + ".xlsx",
                    MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
            case "pdf" -> new FilePayload(pdf(table), safe + ".pdf", MediaType.APPLICATION_PDF);
            case "csv" -> new FilePayload(csv(table).getBytes(StandardCharsets.UTF_8), safe + ".csv", MediaType.parseMediaType("text/csv"));
            default -> throw ApiException.badRequest("Use csv, xlsx or pdf");
        };
    }

    private String csv(ReportTable table) {
        StringBuilder builder = new StringBuilder();
        builder.append(escape(table.title())).append('\n');
        builder.append(String.join(",", table.columns().stream().map(this::escape).toList())).append('\n');
        for (List<String> row : table.rows()) {
            builder.append(String.join(",", row.stream().map(this::escape).toList())).append('\n');
        }
        if (!table.totals().isEmpty()) {
            builder.append(String.join(",", table.totals().stream().map(this::escape).toList())).append('\n');
        }
        return builder.toString();
    }

    private String escape(String value) {
        String text = value == null ? "" : value;
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }

    private byte[] xlsx(ReportTable table) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            XSSFSheet sheet = workbook.createSheet(table.title().substring(0, Math.min(31, table.title().length())));
            int index = 0;
            Row title = sheet.createRow(index++);
            title.createCell(0).setCellValue(table.title());
            Row header = sheet.createRow(index++);
            for (int i = 0; i < table.columns().size(); i++) {
                header.createCell(i).setCellValue(table.columns().get(i));
            }
            for (List<String> data : table.rows()) {
                Row row = sheet.createRow(index++);
                for (int i = 0; i < data.size(); i++) {
                    row.createCell(i).setCellValue(data.get(i));
                }
            }
            if (!table.totals().isEmpty()) {
                Row total = sheet.createRow(index);
                for (int i = 0; i < table.totals().size(); i++) {
                    total.createCell(i).setCellValue(table.totals().get(i));
                }
            }
            for (int i = 0; i < table.columns().size(); i++) {
                sheet.autoSizeColumn(i);
            }
            workbook.write(output);
            return output.toByteArray();
        } catch (Exception ex) {
            throw ApiException.badRequest("Could not build the spreadsheet");
        }
    }

    private byte[] pdf(ReportTable table) {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4.rotate(), 36, 36, 36, 36);
            PdfWriter.getInstance(document, output);
            document.open();
            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, new Color(255, 138, 0));
            Font headFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE);
            Font cellFont = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);
            document.add(new Paragraph(table.title(), titleFont));
            document.add(new Paragraph("JoelFinance  ·  Printable report", FontFactory.getFont(FontFactory.HELVETICA, 9, Color.DARK_GRAY)));
            document.add(new Paragraph(" "));
            PdfPTable pdfTable = new PdfPTable(Math.max(1, table.columns().size()));
            pdfTable.setWidthPercentage(100);
            for (String column : table.columns()) {
                PdfPCell cell = new PdfPCell(new Phrase(column, headFont));
                cell.setBackgroundColor(new Color(17, 17, 17));
                cell.setPadding(6);
                pdfTable.addCell(cell);
            }
            boolean shade = false;
            for (List<String> row : pad(table.rows(), table.columns().size())) {
                for (String value : row) {
                    PdfPCell cell = new PdfPCell(new Phrase(value == null ? "" : value, cellFont));
                    cell.setPadding(5);
                    if (shade) {
                        cell.setBackgroundColor(new Color(255, 240, 220));
                    }
                    pdfTable.addCell(cell);
                }
                shade = !shade;
            }
            for (String total : pad(List.of(table.totals()), table.columns().size()).get(0)) {
                PdfPCell cell = new PdfPCell(new Phrase(total == null ? "" : total, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9)));
                cell.setPadding(5);
                cell.setHorizontalAlignment(Element.ALIGN_LEFT);
                pdfTable.addCell(cell);
            }
            document.add(pdfTable);
            document.close();
            return output.toByteArray();
        } catch (Exception ex) {
            throw ApiException.badRequest("Could not build the PDF");
        }
    }

    private List<List<String>> pad(List<List<String>> rows, int width) {
        List<List<String>> padded = new ArrayList<>();
        for (List<String> row : rows) {
            List<String> copy = new ArrayList<>(row);
            while (copy.size() < width) {
                copy.add("");
            }
            if (copy.size() > width) {
                copy = new ArrayList<>(copy.subList(0, width));
            }
            padded.add(copy);
        }
        return padded;
    }
}
