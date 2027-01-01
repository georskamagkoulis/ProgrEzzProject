package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import gr.skam.tutor.dto.DayWishInput;
import gr.skam.tutor.dto.RegionWishInput;
import gr.skam.tutor.dto.WishesInput;
import gr.skam.tutor.entity.Region;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.repository.TeacherRegionRepository;
import gr.skam.tutor.repository.TeacherRepository;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class DefaultWishService implements WishService {

    /** Enough for a teacher, and few enough to read what was not kept. */
    private static final int MAX_WISHES = 10;

    private final TeacherRepository teachers;
    private final TeacherRegionRepository choices;
    private final SavedWishes saved;
    private final Validator validator;

    DefaultWishService(TeacherRepository teachers, TeacherRegionRepository choices,
            SavedWishes saved, Validator validator) {
        this.teachers = teachers;
        this.choices = choices;
        this.saved = saved;
        this.validator = validator;
    }

    @Override
    @Transactional(readOnly = true)
    public WishesInput wishes(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        return saved.of(teacherId);
    }

    @Override
    public void replaceWishes(Long teacherId, WishesInput input) {
        // Also keeps a region from being removed while a wish about it is saved.
        Teachers.lock(teachers, teacherId);
        Problems problems = new Problems();
        problems.validate(validator, input);
        if (input.regions().size() + input.days().size() > MAX_WISHES) {
            problems.add("wishes", ProblemCode.TOO_LONG);
        }
        checkRegions(teacherId, input.regions(), problems);
        checkDays(input.days(), problems);
        problems.throwIfAny();

        WishesInput wishes = inOrder(input);
        if (!wishes.equals(saved.of(teacherId))) {
            saved.replace(teacherId, wishes);
        }
    }

    // Missing parts are already reported as REQUIRED by Bean Validation, here and below.
    private void checkRegions(Long teacherId, List<RegionWishInput> wishes, Problems problems) {
        Set<Long> known = choices.findRegions(teacherId).stream()
                .map(Region::getId)
                .collect(Collectors.toSet());
        Set<Long> seen = new HashSet<>();
        for (int i = 0; i < wishes.size(); i++) {
            RegionWishInput wish = wishes.get(i);
            if (wish == null) {
                continue;
            }
            String field = "regions[" + i + "]";
            if (Set.copyOf(wish.days().stream().filter(Objects::nonNull).toList()).size()
                    == DayOfWeek.values().length) {
                problems.add(field + ".days", ProblemCode.INVALID);
            }
            if (wish.regionId() == null) {
                continue;
            }
            if (!known.contains(wish.regionId())) {
                problems.add(field + ".regionId", ProblemCode.UNKNOWN_REGION);
            } else if (!seen.add(wish.regionId())) {
                problems.add(field + ".regionId", ProblemCode.DUPLICATE);
            }
        }
    }

    private static void checkDays(List<DayWishInput> wishes, Problems problems) {
        Set<DayOfWeek> seen = EnumSet.noneOf(DayOfWeek.class);
        for (int i = 0; i < wishes.size(); i++) {
            DayWishInput wish = wishes.get(i);
            if (wish != null && wish.day() != null && !seen.add(wish.day())) {
                problems.add("days[" + i + "].day", ProblemCode.DUPLICATE);
            }
        }
    }

    /** As {@link SavedWishes#of} reads them back, so that equal wishes compare as equal. */
    private static WishesInput inOrder(WishesInput input) {
        return new WishesInput(
                input.regions().stream()
                        .map(wish -> new RegionWishInput(wish.regionId(), wish.rule(),
                                wish.days().stream().distinct().sorted().toList()))
                        .sorted(Comparator.comparing(RegionWishInput::regionId))
                        .toList(),
                input.days().stream()
                        .sorted(Comparator.comparing(DayWishInput::day))
                        .toList());
    }
}
