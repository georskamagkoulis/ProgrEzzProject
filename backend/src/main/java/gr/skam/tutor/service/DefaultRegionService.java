package gr.skam.tutor.service;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import gr.skam.tutor.dto.OwnRegion;
import gr.skam.tutor.dto.RegionInput;
import gr.skam.tutor.dto.RegionOption;
import gr.skam.tutor.entity.Region;
import gr.skam.tutor.entity.TeacherRegion;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.repository.RegionRepository;
import gr.skam.tutor.repository.TeacherRegionRepository;
import gr.skam.tutor.repository.TeacherRepository;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class DefaultRegionService implements RegionService {

    /** More would need hundreds of travel times; the ready regions of Athens are 25. */
    private static final int MAX_REGIONS = 40;

    private static final String NAME = "name";

    private final TeacherRepository teachers;
    private final RegionRepository allRegions;
    private final TeacherRegionRepository choices;
    private final RegionRemoval removal;
    private final Validator validator;

    DefaultRegionService(TeacherRepository teachers, RegionRepository allRegions,
            TeacherRegionRepository choices, RegionRemoval removal, Validator validator) {
        this.teachers = teachers;
        this.allRegions = allRegions;
        this.choices = choices;
        this.removal = removal;
        this.validator = validator;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OwnRegion> regions(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        return choices.findRegions(teacherId).stream()
                .map(DefaultRegionService::view)
                .sorted(Comparator.comparing(OwnRegion::name, GreekOrder.names()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<RegionOption> ready() {
        return allRegions.findReady().stream()
                .map(region -> new RegionOption(region.getId(), region.getName()))
                .sorted(Comparator.comparing(RegionOption::name, GreekOrder.names()))
                .toList();
    }

    @Override
    public OwnRegion add(Long teacherId, RegionInput input) {
        // Two regions at once are counted, and compared, one after the other.
        Teachers.lock(teachers, teacherId);
        Problems problems = new Problems();
        problems.validate(validator, input);
        List<Region> chosen = choices.findRegions(teacherId);
        if (chosen.size() >= MAX_REGIONS) {
            problems.add("regions", ProblemCode.TOO_LONG);
        }
        problems.throwIfAny();

        Region region = named(teacherId, input.name())
                .orElseGet(() -> allRegions.save(new Region(teacherId, input.name())));
        if (choices.existsByTeacherIdAndRegionId(teacherId, region.getId())) {
            problems.add(NAME, ProblemCode.DUPLICATE);
        }
        problems.throwIfAny();
        choices.save(new TeacherRegion(teacherId, region));
        return view(region);
    }

    @Override
    public void rename(Long teacherId, Long regionId, RegionInput input) {
        Teachers.lock(teachers, teacherId);
        Region region = removal.chosen(teacherId, regionId).getRegion();
        Problems problems = new Problems();
        problems.validate(validator, input);
        if (!region.isAddedByTeacher()) {
            problems.add(NAME, ProblemCode.CANNOT_CHANGE);
        }
        problems.throwIfAny();
        if (named(teacherId, input.name())
                .filter(other -> !other.getId().equals(regionId))
                .isPresent()) {
            problems.add(NAME, ProblemCode.DUPLICATE);
        }
        problems.throwIfAny();

        region.rename(input.name());
    }

    @Override
    public void remove(Long teacherId, Long regionId) {
        // Adding a student and saving the week take the same lock, so nothing starts to need the
        // region while it goes.
        Teachers.lock(teachers, teacherId);
        removal.remove(teacherId, regionId);
    }

    /** The region that has this name already, among those the teacher may see. */
    private Optional<Region> named(Long teacherId, String name) {
        Comparator<String> sameName = GreekOrder.sameLetters();
        return allRegions.findVisibleTo(teacherId).stream()
                .filter(region -> sameName.compare(region.getName(), name) == 0)
                .min(Comparator.comparing(Region::getId));
    }

    private static OwnRegion view(Region region) {
        return new OwnRegion(region.getId(), region.getName(), region.isAddedByTeacher());
    }
}
