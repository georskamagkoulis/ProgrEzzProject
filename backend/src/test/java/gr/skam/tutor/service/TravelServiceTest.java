package gr.skam.tutor.service;

import java.util.ArrayList;
import java.util.List;

import gr.skam.tutor.dto.RegionOption;
import gr.skam.tutor.dto.TravelTimeInput;
import gr.skam.tutor.dto.TravelTimesInput;
import gr.skam.tutor.exception.DataProblem;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.repository.TravelTimeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static gr.skam.tutor.service.ServiceTestConfig.problemsOf;
import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Import(ServiceTestConfig.class)
class TravelServiceTest {

    private final TravelService service;
    private final StudentFixtures fixtures;
    private final TravelTimeRepository travelTimes;

    private Long teacherId;

    TravelServiceTest(TravelService service, StudentFixtures fixtures,
            TravelTimeRepository travelTimes) {
        this.service = service;
        this.fixtures = fixtures;
        this.travelTimes = travelTimes;
    }

    @BeforeEach
    void createTeacher() {
        teacherId = fixtures.teacher("maria@example.gr");
    }

    private TravelTimeInput travel(String one, String other, int minutes) {
        return new TravelTimeInput(fixtures.regionId(one), fixtures.regionId(other), minutes);
    }

    @Test
    void regionsComeInGreekAlphabeticalOrder() {
        List<String> names = service.regions().stream().map(RegionOption::name).toList();

        assertThat(names).hasSize(25)
                .startsWith("Αγία Παρασκευή", "Άγιος Δημήτριος", "Αμπελόκηποι")
                .endsWith("Χαλάνδρι", "Ψυχικό");
    }

    @Test
    void newTravelTimesReplaceTheOldOnes() {
        service.replaceTravelTimes(teacherId, new TravelTimesInput(List.of(
                travel("Γαλάτσι", "Πατήσια", 15), travel("Γαλάτσι", "Κυψέλη", 20))));
        service.replaceTravelTimes(teacherId, new TravelTimesInput(List.of(
                travel("Ψυχικό", "Χαλάνδρι", 12))));

        assertThat(travelTimes.findByTeacherId(teacherId)).singleElement()
                .satisfies(travel -> assertThat(travel.getMinutes()).isEqualTo(12));
    }

    @Test
    void aMissingListClearsTheTravelTimes() {
        service.replaceTravelTimes(teacherId, new TravelTimesInput(List.of(
                travel("Γαλάτσι", "Πατήσια", 15))));
        service.replaceTravelTimes(teacherId, new TravelTimesInput(null));

        assertThat(travelTimes.findByTeacherId(teacherId)).isEmpty();
    }

    @Test
    void reportsUnknownSameRepeatedAndMissingEntries() {
        List<TravelTimeInput> entries = new ArrayList<>(List.of(
                travel("Γαλάτσι", "Πατήσια", 15),
                new TravelTimeInput(fixtures.regionId("Γαλάτσι"), -1L, 10),
                travel("Γαλάτσι", "Γαλάτσι", 5),
                travel("Πατήσια", "Γαλάτσι", 15),
                travel("Κυψέλη", "Πατήσια", 0),
                new TravelTimeInput(null, fixtures.regionId("Κυψέλη"), null)));
        entries.add(null);
        entries.addAll(List.of(travel("Κυψέλη", "Ψυχικό", 20), travel("Κυψέλη", "Γαλάτσι", 10),
                travel("Πεύκη", "Γαλάτσι", 30), travel("Ψυχικό", "Κυψέλη", 300)));

        assertThat(problemsOf(() -> service.replaceTravelTimes(teacherId,
                new TravelTimesInput(entries)))).containsExactly(
                        new DataProblem("travelTimes[4].minutes", ProblemCode.OUT_OF_RANGE),
                        new DataProblem("travelTimes[5].minutes", ProblemCode.REQUIRED),
                        new DataProblem("travelTimes[5].regionId", ProblemCode.REQUIRED),
                        new DataProblem("travelTimes[6]", ProblemCode.REQUIRED),
                        new DataProblem("travelTimes[10].minutes", ProblemCode.OUT_OF_RANGE),
                        new DataProblem("travelTimes[1]", ProblemCode.UNKNOWN_REGION),
                        new DataProblem("travelTimes[2]", ProblemCode.SAME_REGION),
                        new DataProblem("travelTimes[3]", ProblemCode.DUPLICATE),
                        new DataProblem("travelTimes[10]", ProblemCode.DUPLICATE));
        assertThat(travelTimes.findByTeacherId(teacherId)).isEmpty();
    }
}
