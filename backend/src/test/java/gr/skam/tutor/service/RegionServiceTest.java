package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.OwnRegion;
import gr.skam.tutor.dto.RegionInput;
import gr.skam.tutor.dto.RegionOption;
import gr.skam.tutor.dto.TeacherInput;
import gr.skam.tutor.exception.DataProblem;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static gr.skam.tutor.service.ServiceTestConfig.problemsOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Listing, adding and renaming regions; removing them is in {@link RegionRemovalTest}. */
@DataJpaTest
@Import(ServiceTestConfig.class)
class RegionServiceTest {

    private static final String STAVROS = "Σταυρός";
    private static final String GALATSI = "Γαλάτσι";

    private final RegionService service;
    private final TeacherService teachers;
    private final RegionFixtures ready;

    private Long lamia;
    private Long athens;

    RegionServiceTest(RegionService service, TeacherService teachers, RegionFixtures ready) {
        this.service = service;
        this.teachers = teachers;
        this.ready = ready;
    }

    @BeforeEach
    void createTwoTeachers() {
        lamia = teachers.register(new TeacherInput("Μαρία", "maria@example.gr"));
        athens = teachers.register(new TeacherInput("Νίκος", "nikos@example.gr"));
    }

    private OwnRegion add(Long teacherId, String name) {
        return service.add(teacherId, new RegionInput(name));
    }

    private List<String> names(Long teacherId) {
        return service.regions(teacherId).stream().map(OwnRegion::name).toList();
    }

    private void assertNameRefused(String name, ProblemCode code) {
        assertThat(problemsOf(() -> add(lamia, name)))
                .containsExactly(new DataProblem("name", code));
    }

    @Test
    void theReadyRegionsComeInGreekAlphabeticalOrderWithoutThoseOfTeachers() {
        add(lamia, STAVROS);

        assertThat(service.ready()).extracting(RegionOption::name).hasSize(25)
                .startsWith("Αγία Παρασκευή", "Άγιος Δημήτριος", "Αμπελόκηποι")
                .endsWith("Χαλάνδρι", "Ψυχικό");
    }

    @Test
    void aNewTeacherStartsWithNoRegionAndAddsTheirOwn() {
        assertThat(service.regions(lamia)).isEmpty();

        add(lamia, STAVROS);
        add(lamia, "  Λαμία,   κέντρο ");
        add(lamia, "Άνω Λιανοκλάδι");

        assertThat(service.regions(lamia)).allMatch(OwnRegion::added);
        assertThat(names(lamia)).containsExactly("Άνω Λιανοκλάδι", "Λαμία, κέντρο", STAVROS);
    }

    @Test
    void aRegionOfOneTeacherIsNotSeenByAnother() {
        OwnRegion first = add(lamia, STAVROS);
        OwnRegion second = add(athens, STAVROS);

        assertThat(second.id()).isNotEqualTo(first.id());
        assertThat(service.regions(athens)).containsExactly(second);
    }

    @ParameterizedTest
    @ValueSource(strings = {GALATSI, "ΓΑΛΑΤΣΙ", " γαλατσι "})
    void aReadyRegionIsFoundByItsNameWhateverTheAccentsAndCapitals(String typed) {
        assertThat(add(lamia, typed))
                .isEqualTo(new OwnRegion(ready.id(GALATSI), GALATSI, false));
        assertNameRefused(typed, ProblemCode.DUPLICATE);
    }

    @ParameterizedTest
    @CsvSource({
        "Όθωνος 12, INVALID",
        "12, INVALID",
        "-, INVALID",
        "'  ', REQUIRED",
        ", REQUIRED"
    })
    void aNameThatMayBeAnAddressOrIsNoNameIsRefused(String name, ProblemCode code) {
        assertNameRefused(name, code);
        assertThat(service.regions(lamia)).isEmpty();
    }

    @Test
    void aNameIsUpToEightyCharacters() {
        assertNameRefused("α".repeat(81), ProblemCode.TOO_LONG);
        assertThat(add(lamia, "α".repeat(80)).name()).hasSize(80);
    }

    @Test
    void fortyRegionsAreTheMost() {
        ready.chooseAllReady(lamia);
        for (int i = 0; i < 15; i++) {
            add(lamia, "Χωριό " + "α".repeat(i + 1));
        }

        assertThat(problemsOf(() -> add(lamia, STAVROS)))
                .containsExactly(new DataProblem("regions", ProblemCode.TOO_LONG));
    }

    @Test
    void aRegionTheTeacherAddedIsRenamedAndStaysTheSame() {
        OwnRegion region = add(lamia, "Σταβρος");

        service.rename(lamia, region.id(), new RegionInput(STAVROS));
        // Only the capitals differ from its own name: not a duplicate of itself.
        service.rename(lamia, region.id(), new RegionInput("ΣΤΑΥΡΟΣ"));

        assertThat(service.regions(lamia))
                .containsExactly(new OwnRegion(region.id(), "ΣΤΑΥΡΟΣ", true));
    }

    @Test
    void aNewNameMayNotBeThatOfAnotherRegion() {
        Long region = add(lamia, STAVROS).id();
        add(lamia, "Ροδίτσα");

        for (String taken : List.of("ροδιτσα", GALATSI)) {
            assertThat(problemsOf(() -> service.rename(lamia, region, new RegionInput(taken))))
                    .containsExactly(new DataProblem("name", ProblemCode.DUPLICATE));
        }
    }

    @Test
    void aReadyRegionKeepsItsNameForEveryone() {
        Long galatsi = add(lamia, GALATSI).id();

        assertThat(problemsOf(() -> service.rename(lamia, galatsi, new RegionInput(STAVROS))))
                .containsExactly(new DataProblem("name", ProblemCode.CANNOT_CHANGE));
    }

    @Test
    void aTeacherCannotTouchARegionTheyDoNotWorkIn() {
        Long region = add(lamia, STAVROS).id();
        Long galatsi = ready.id(GALATSI);

        for (Long other : List.of(region, galatsi, -1L)) {
            assertThatThrownBy(() -> service.rename(athens, other, new RegionInput("Άλλο")))
                    .isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> service.remove(athens, other))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
        assertThat(names(lamia)).containsExactly(STAVROS);
    }
}
