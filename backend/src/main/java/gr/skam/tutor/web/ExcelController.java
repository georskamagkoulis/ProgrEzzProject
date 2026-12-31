package gr.skam.tutor.web;

import java.time.LocalDate;

import gr.skam.tutor.dto.SignedInTeacher;
import gr.skam.tutor.service.TimetableExcel;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** The timetable in use as an Excel file; 404 until the teacher chooses one. */
@RestController
class ExcelController {

    private static final String XLSX =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final TimetableExcel excel;

    ExcelController(TimetableExcel excel) {
        this.excel = excel;
    }

    @GetMapping(path = "/api/timetables/active/excel", produces = XLSX)
    ResponseEntity<byte[]> everyWeek(@AuthenticationPrincipal SignedInTeacher teacher) {
        return file("programma.xlsx", excel.everyWeek(teacher.teacherId()));
    }

    /** With the dates and the confirmed changes of that week. */
    @GetMapping(path = "/api/weeks/{weekStart}/excel", produces = XLSX)
    ResponseEntity<byte[]> week(@AuthenticationPrincipal SignedInTeacher teacher,
            @PathVariable LocalDate weekStart) {
        return file("programma-" + weekStart + ".xlsx",
                excel.week(teacher.teacherId(), weekStart));
    }

    private static ResponseEntity<byte[]> file(String name, byte[] content) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(name).build().toString())
                .body(content);
    }
}
