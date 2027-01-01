package gr.skam.tutor.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import gr.skam.tutor.dto.LessonChange;
import gr.skam.tutor.dto.TeachingWeek;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.dto.TimetableSeat;
import gr.skam.tutor.dto.WishesNotKept;
import gr.skam.tutor.exception.ResourceNotFoundException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The files as Excel would show them. */
class DefaultTimetableExcelTest {

    private static final Long TEACHER = 1L;
    private static final LocalDate MONDAY = LocalDate.of(2026, 9, 7);
    private static final LocalTime FOUR = LocalTime.of(16, 0);
    private static final LocalTime HALF_PAST_FIVE = LocalTime.of(17, 30);
    private static final String HISTORY = "Ιστορία";

    private final TimetableService timetables = mock(TimetableService.class);
    private final TeachingWeekService weeks = mock(TeachingWeekService.class);
    private final TimetableExcel excel = new DefaultTimetableExcel(timetables, weeks);

    @Test
    void everyWeekHasARowPerLessonWithItsStudents() throws IOException {
        useTimetable(lesson(1, DayOfWeek.TUESDAY, "Άννα", "Νίκος"));

        assertThat(rows(excel.everyWeek(TEACHER))).containsExactly(
                List.of("Μέρα", "Από", "Έως", "Μάθημα", "Μαθητές", "Στο σπίτι", "Περιοχή"),
                List.of("Τρίτη", "16:00", "17:30", HISTORY, "Άννα, Νίκος", "Άννα", "Γαλάτσι"));
    }

    @Test
    void aWeekHasDatesAndSaysWhatIsUnusual() throws IOException {
        TimetableLesson usual = lesson(1, DayOfWeek.TUESDAY, "Άννα");
        TimetableLesson madeUp = lesson(1, DayOfWeek.SUNDAY, "Άννα");
        TimetableLesson moved = lesson(2, DayOfWeek.THURSDAY, "Ζωή");
        TimetableLesson cancelled = lesson(3, DayOfWeek.MONDAY, "Νίκος");
        TimetableLesson asAlways = lesson(4, DayOfWeek.FRIDAY, "Μάνος");
        when(weeks.week(TEACHER, MONDAY)).thenReturn(new TeachingWeek(MONDAY,
                List.of(moved, asAlways, madeUp),
                List.of(new LessonChange(usual, DayOfWeek.SUNDAY, FOUR, HALF_PAST_FIVE)),
                List.of(new LessonChange(moved, DayOfWeek.THURSDAY, FOUR, HALF_PAST_FIVE)),
                List.of(cancelled), 0, List.of(), true));

        List<List<String>> rows = rows(excel.week(TEACHER, MONDAY));

        assertThat(rows.getFirst()).startsWith("Μέρα", "Ημερομηνία", "Από").endsWith("Σημείωση");
        assertThat(rows).extracting(List::getFirst)
                .containsExactly("Μέρα", "Δευτέρα", "Πέμπτη", "Παρασκευή", "Κυριακή");
        assertThat(rows).extracting(row -> row.get(1))
                .containsExactly("Ημερομηνία", "7/9/2026", "10/9/2026", "11/9/2026", "13/9/2026");
        assertThat(rows).extracting(List::getLast).containsExactly("Σημείωση", "Δεν γίνεται",
                "Άλλαξε ώρα (κανονικά Πέμπτη 16:00-17:30)", "",
                "Αναπλήρωση (κανονικά Τρίτη 16:00-17:30)");
    }

    /** Names come from a form that anyone with the link can fill in. */
    @Test
    void aNameThatLooksLikeAFormulaStaysText() throws IOException {
        String name = "=HYPERLINK(\"https://example.com\")";
        useTimetable(lesson(1, DayOfWeek.MONDAY, name));

        try (XSSFWorkbook workbook = open(excel.everyWeek(TEACHER))) {
            Cell students = workbook.getSheetAt(0).getRow(1).getCell(4);
            assertThat(students.getCellType()).isEqualTo(CellType.STRING);
            assertThat(students.getStringCellValue()).isEqualTo(name);
            // Still text after someone edits the cell in Excel.
            assertThat(students.getCellStyle().getQuotePrefixed()).isTrue();
        }
    }

    @Test
    void timesAndDatesAreNumbersThatExcelCanSort() throws IOException {
        when(weeks.week(TEACHER, MONDAY)).thenReturn(new TeachingWeek(MONDAY,
                List.of(lesson(1, DayOfWeek.TUESDAY, "Άννα")), List.of(), List.of(), List.of(),
                2, List.of(), false));

        try (XSSFWorkbook workbook = open(excel.week(TEACHER, MONDAY))) {
            Row row = workbook.getSheetAt(0).getRow(1);
            assertThat(row.getCell(1).getLocalDateTimeCellValue().toLocalDate())
                    .isEqualTo(MONDAY.plusDays(1));
            assertThat(row.getCell(2).getLocalDateTimeCellValue().toLocalTime()).isEqualTo(FOUR);
        }
    }

    @Test
    void aTimetableWithoutLessonsHasOnlyHeadings() throws IOException {
        useTimetable();

        assertThat(rows(excel.everyWeek(TEACHER))).hasSize(1);
    }

    @Test
    void withoutATimetableInUseThereIsNoFile() {
        when(timetables.active(TEACHER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> excel.everyWeek(TEACHER))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private void useTimetable(TimetableLesson... lessons) {
        when(timetables.active(TEACHER)).thenReturn(Optional.of(
                new Timetable(7, List.of(lessons), List.of(), true, false, List.of(),
                WishesNotKept.NONE)));
    }

    /** At the home of the first student. */
    private static TimetableLesson lesson(long id, DayOfWeek day, String... students) {
        List<TimetableSeat> seats = new ArrayList<>();
        for (String student : students) {
            seats.add(new TimetableSeat(seats.size() + 1L, student, 1));
        }
        return new TimetableLesson(id, day, FOUR, HALF_PAST_FIVE, HISTORY, students[0],
                "Γαλάτσι", seats);
    }

    private static List<List<String>> rows(byte[] file) throws IOException {
        DataFormatter shown = new DataFormatter();
        List<List<String>> rows = new ArrayList<>();
        try (XSSFWorkbook workbook = open(file)) {
            Sheet sheet = workbook.getSheetAt(0);
            for (Row row : sheet) {
                List<String> cells = new ArrayList<>();
                row.forEach(cell -> cells.add(shown.formatCellValue(cell)));
                rows.add(cells);
            }
        }
        return rows;
    }

    private static XSSFWorkbook open(byte[] file) throws IOException {
        return new XSSFWorkbook(new ByteArrayInputStream(file));
    }
}
