package gr.skam.tutor.service;

import java.util.Map;
import java.util.Optional;

/**
 * Today's names of a teacher's students and subjects, and of the regions.
 *
 * <p>The database deletes what refers to a student or subject together with it, so every id
 * read in the same transaction has a name; a missing one is a bug.
 */
record NameBook(Map<Long, String> studentNamesById, Map<Long, String> subjectNamesById,
        Map<Long, String> regionNamesById) {

    NameBook {
        studentNamesById = Map.copyOf(studentNamesById);
        subjectNamesById = Map.copyOf(subjectNamesById);
        regionNamesById = Map.copyOf(regionNamesById);
    }

    String student(Long id) {
        return name(studentNamesById, id, "student");
    }

    String subject(Long id) {
        return name(subjectNamesById, id, "subject");
    }

    String region(Long id) {
        return name(regionNamesById, id, "region");
    }

    private static String name(Map<Long, String> namesById, Long id, String kind) {
        return Optional.ofNullable(namesById.get(id))
                .orElseThrow(() -> new IllegalStateException("No name for " + kind + " " + id));
    }
}
