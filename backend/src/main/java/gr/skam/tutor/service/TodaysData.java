package gr.skam.tutor.service;

import java.util.List;
import java.util.Map;

import gr.skam.tutor.dto.WishesInput;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.WeeklyInterval;

/**
 * The teacher's data today that a saved timetable is compared with, read in the same
 * transaction as the timetable ({@link TimetableChanges}).
 *
 * @param work the working hours, with touching windows joined, school hours not taken out
 * @param school the tutoring school's hours
 * @param makeup the spare hours for cancelled lessons, with touching windows joined
 * @param minutesByGroupSize the length of a lesson for each group size the teacher set
 * @param wishes what the teacher wishes of the timetable
 * @param students every student of the teacher, with their makeup hours
 */
record TodaysData(List<WeeklyInterval> work, List<WeeklyInterval> school,
        List<WeeklyInterval> makeup, Map<Integer, Integer> minutesByGroupSize,
        WishesInput wishes, List<Student> students) {

    TodaysData {
        work = List.copyOf(work);
        school = List.copyOf(school);
        makeup = List.copyOf(makeup);
        minutesByGroupSize = Map.copyOf(minutesByGroupSize);
        students = List.copyOf(students);
    }
}
