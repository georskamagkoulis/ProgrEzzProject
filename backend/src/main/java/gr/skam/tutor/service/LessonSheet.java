package gr.skam.tutor.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.dto.TimetableSeat;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.PrintSetup;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Lessons as an Excel file with a single sheet: a row of headings, and one row per lesson in the
 * order given. Dates and times are real ones, not text, so Excel can sort and add them. What
 * people typed is marked as text, as with an apostrophe in front: Excel does not take it for a
 * formula, whatever it starts with, also after the teacher edits the cell.
 */
final class LessonSheet {

    private static final double SECONDS_IN_A_DAY = 86_400;
    /** Excel measures the width of a column in 1/256 of a character. */
    private static final int CHARACTER = 256;

    /** A column: its heading, its width in characters, and how it fills its cell. */
    private record Column(String heading, int width, BiConsumer<Cell, TimetableLesson> fill) {
    }

    private LessonSheet() {
        // Static helper only.
    }

    /** The lessons of every week, without dates. */
    static byte[] everyWeek(List<TimetableLesson> lessons) {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            return write(workbook, columns(workbook), lessons);
        } catch (IOException failure) {
            throw new UncheckedIOException("Excel file in memory", failure);
        }
    }

    /** The lessons of the week of this Monday; notes are by lesson id, for some of them. */
    static byte[] week(LocalDate monday, List<TimetableLesson> lessons, Map<Long, String> notes) {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            CellStyle date = style(workbook, "d/m/yyyy");
            List<Column> columns = new ArrayList<>(columns(workbook));
            columns.add(1, new Column("Ημερομηνία", 13, (cell, lesson) -> {
                cell.setCellValue(monday.plusDays(
                        lesson.day().getValue() - DayOfWeek.MONDAY.getValue()));
                cell.setCellStyle(date);
            }));
            columns.add(new Column("Σημείωση", 45, (cell, lesson) ->
                    cell.setCellValue(notes.getOrDefault(lesson.id(), ""))));
            return write(workbook, columns, lessons);
        } catch (IOException failure) {
            throw new UncheckedIOException("Excel file in memory", failure);
        }
    }

    private static List<Column> columns(XSSFWorkbook workbook) {
        CellStyle time = style(workbook, "hh:mm");
        CellStyle text = workbook.createCellStyle();
        text.setQuotePrefixed(true);
        return List.of(
                new Column("Μέρα", 12, (cell, lesson) ->
                        cell.setCellValue(MailText.day(lesson.day()))),
                new Column("Από", 8, (cell, lesson) -> fillTime(cell, lesson.start(), time)),
                new Column("Έως", 8, (cell, lesson) -> fillTime(cell, lesson.end(), time)),
                new Column("Μάθημα", 22, (cell, lesson) ->
                        fillText(cell, lesson.subject(), text)),
                new Column("Μαθητές", 45, (cell, lesson) -> fillText(cell, names(lesson), text)),
                new Column("Στο σπίτι", 25, (cell, lesson) ->
                        fillText(cell, lesson.host(), text)),
                new Column("Περιοχή", 20, (cell, lesson) ->
                        fillText(cell, lesson.region(), text)));
    }

    private static String names(TimetableLesson lesson) {
        return lesson.students().stream()
                .map(TimetableSeat::fullName)
                .collect(Collectors.joining(", "));
    }

    private static void fillText(Cell cell, String value, CellStyle style) {
        cell.setCellValue(value);
        cell.setCellStyle(style);
    }

    /** Excel keeps a time as the part of the day that has passed. */
    private static void fillTime(Cell cell, LocalTime time, CellStyle style) {
        cell.setCellValue(time.toSecondOfDay() / SECONDS_IN_A_DAY);
        cell.setCellStyle(style);
    }

    private static byte[] write(XSSFWorkbook workbook, List<Column> columns,
            List<TimetableLesson> lessons) throws IOException {
        Sheet sheet = workbook.createSheet("Πρόγραμμα");
        writeHeadings(workbook, sheet, columns);
        for (TimetableLesson lesson : lessons) {
            Row row = sheet.createRow(sheet.getLastRowNum() + 1);
            for (int index = 0; index < columns.size(); index++) {
                columns.get(index).fill().accept(row.createCell(index), lesson);
            }
        }
        sheet.setAutoFilter(
                new CellRangeAddress(0, sheet.getLastRowNum(), 0, columns.size() - 1));
        sheet.createFreezePane(0, 1);
        fitOnAPage(sheet);
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        workbook.write(file);
        return file.toByteArray();
    }

    private static void writeHeadings(XSSFWorkbook workbook, Sheet sheet, List<Column> columns) {
        Font bold = workbook.createFont();
        bold.setBold(true);
        CellStyle heading = workbook.createCellStyle();
        heading.setFont(bold);
        Row row = sheet.createRow(0);
        for (int index = 0; index < columns.size(); index++) {
            Column column = columns.get(index);
            Cell cell = row.createCell(index);
            cell.setCellValue(column.heading());
            cell.setCellStyle(heading);
            // Fixed: measuring the text needs fonts, which a server may not have.
            sheet.setColumnWidth(index, column.width() * CHARACTER);
        }
    }

    /** Printed sideways on A4, as wide as the page and as many pages long as it takes. */
    private static void fitOnAPage(Sheet sheet) {
        PrintSetup print = sheet.getPrintSetup();
        print.setLandscape(true);
        print.setPaperSize(PrintSetup.A4_PAPERSIZE);
        print.setFitWidth((short) 1);
        print.setFitHeight((short) 0);
        sheet.setFitToPage(true);
    }

    private static CellStyle style(XSSFWorkbook workbook, String format) {
        CellStyle style = workbook.createCellStyle();
        style.setDataFormat(workbook.createDataFormat().getFormat(format));
        return style;
    }
}
