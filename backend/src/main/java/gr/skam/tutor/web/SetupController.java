package gr.skam.tutor.web;

import gr.skam.tutor.dto.DurationsInput;
import gr.skam.tutor.dto.ReadinessReport;
import gr.skam.tutor.dto.SignedInTeacher;
import gr.skam.tutor.dto.TravelTimesInput;
import gr.skam.tutor.dto.WeekInput;
import gr.skam.tutor.dto.WishesInput;
import gr.skam.tutor.service.LessonSetupService;
import gr.skam.tutor.service.ReadinessService;
import gr.skam.tutor.service.TravelService;
import gr.skam.tutor.service.WeekService;
import gr.skam.tutor.service.WishService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * What a teacher sets once a year: hours, lesson lengths, travel times and wishes. Each is read and
 * replaced as a whole, so sending the same thing twice changes nothing.
 */
@RestController
@RequestMapping("/api")
class SetupController {

    private final WeekService weeks;
    private final LessonSetupService lessons;
    private final TravelService travel;
    private final WishService teacherWishes;
    private final ReadinessService readiness;

    SetupController(WeekService weeks, LessonSetupService lessons, TravelService travel,
            WishService teacherWishes, ReadinessService readiness) {
        this.weeks = weeks;
        this.lessons = lessons;
        this.travel = travel;
        this.teacherWishes = teacherWishes;
        this.readiness = readiness;
    }

    @GetMapping("/week")
    WeekInput week(@AuthenticationPrincipal SignedInTeacher teacher) {
        return weeks.week(teacher.teacherId());
    }

    @PutMapping("/week")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void replaceWeek(@AuthenticationPrincipal SignedInTeacher teacher,
            @RequestBody WeekInput input) {
        weeks.replaceWeek(teacher.teacherId(), input);
    }

    @GetMapping("/durations")
    DurationsInput durations(@AuthenticationPrincipal SignedInTeacher teacher) {
        return lessons.durations(teacher.teacherId());
    }

    @PutMapping("/durations")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void replaceDurations(@AuthenticationPrincipal SignedInTeacher teacher,
            @RequestBody DurationsInput input) {
        lessons.replaceDurations(teacher.teacherId(), input);
    }

    @GetMapping("/travel-times")
    TravelTimesInput travelTimes(@AuthenticationPrincipal SignedInTeacher teacher) {
        return travel.travelTimes(teacher.teacherId());
    }

    @PutMapping("/travel-times")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void replaceTravelTimes(@AuthenticationPrincipal SignedInTeacher teacher,
            @RequestBody TravelTimesInput input) {
        travel.replaceTravelTimes(teacher.teacherId(), input);
    }

    /** What the teacher would like of every timetable; not kept at any cost. */
    @GetMapping("/wishes")
    WishesInput wishes(@AuthenticationPrincipal SignedInTeacher teacher) {
        return teacherWishes.wishes(teacher.teacherId());
    }

    @PutMapping("/wishes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void replaceWishes(@AuthenticationPrincipal SignedInTeacher teacher,
            @RequestBody WishesInput input) {
        teacherWishes.replaceWishes(teacher.teacherId(), input);
    }

    /** What is still missing before a timetable can be made. */
    @GetMapping("/readiness")
    ReadinessReport whatIsMissing(@AuthenticationPrincipal SignedInTeacher teacher) {
        return readiness.check(teacher.teacherId());
    }
}
