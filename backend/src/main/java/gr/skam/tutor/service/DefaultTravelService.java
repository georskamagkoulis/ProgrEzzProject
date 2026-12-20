package gr.skam.tutor.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import gr.skam.tutor.dto.RegionOption;
import gr.skam.tutor.dto.TravelTimeInput;
import gr.skam.tutor.dto.TravelTimesInput;
import gr.skam.tutor.entity.Region;
import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.entity.TravelTime;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.repository.RegionRepository;
import gr.skam.tutor.repository.TeacherRepository;
import gr.skam.tutor.repository.TravelTimeRepository;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class DefaultTravelService implements TravelService {

    private final TeacherRepository teachers;
    private final TravelTimeRepository storedTimes;
    private final RegionRepository regionRepository;
    private final Validator validator;

    DefaultTravelService(TeacherRepository teachers, TravelTimeRepository storedTimes,
            RegionRepository regionRepository, Validator validator) {
        this.teachers = teachers;
        this.storedTimes = storedTimes;
        this.regionRepository = regionRepository;
        this.validator = validator;
    }

    @Override
    @Transactional(readOnly = true)
    public List<RegionOption> regions() {
        return regionRepository.findAllByOrderByNameAsc().stream()
                .map(region -> new RegionOption(region.getId(), region.getName()))
                .sorted(Comparator.comparing(RegionOption::name, GreekOrder.names()))
                .toList();
    }

    @Override
    public void replaceTravelTimes(Long teacherId, TravelTimesInput input) {
        // Two saves at once (a double tap) run one after the other.
        Teachers.lock(teachers, teacherId);
        Problems problems = new Problems();
        problems.validate(validator, input);
        List<RegionPairInput> pairs = resolve(input, problems);
        problems.throwIfAny();

        storedTimes.deleteByTeacherId(teacherId);
        Teacher teacher = teachers.getReferenceById(teacherId);
        storedTimes.saveAll(pairs.stream()
                .map(pair -> new TravelTime(teacher, pair.one(), pair.other(), pair.minutes()))
                .toList());
    }

    @Override
    @Transactional(readOnly = true)
    public TravelTimesInput travelTimes(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        return new TravelTimesInput(storedTimes.findByTeacherId(teacherId).stream()
                .map(time -> new TravelTimeInput(time.getFromRegionId(), time.getToRegionId(),
                        time.getMinutes()))
                .sorted(Comparator.comparing(TravelTimeInput::regionId)
                        .thenComparing(TravelTimeInput::otherRegionId))
                .toList());
    }

    /** A checked entry: two different known regions, timed for the first time. */
    private record RegionPairInput(Region one, Region other, int minutes) {
    }

    /** Checks each entry against the region list and the entries before it. */
    private List<RegionPairInput> resolve(TravelTimesInput input, Problems problems) {
        List<TravelTimeInput> entries = input.travelTimes();
        Map<Long, Region> regionsById = regionRepository.findAllByOrderByNameAsc().stream()
                .collect(Collectors.toMap(Region::getId, Function.identity()));
        Set<Set<Long>> seenPairs = new HashSet<>();
        List<RegionPairInput> resolved = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            TravelTimeInput entry = entries.get(i);
            // Missing parts are already reported as REQUIRED by Bean Validation.
            if (entry == null || entry.regionId() == null || entry.otherRegionId() == null
                    || entry.minutes() == null) {
                continue;
            }
            Region one = regionsById.get(entry.regionId());
            Region other = regionsById.get(entry.otherRegionId());
            Optional<ProblemCode> problem = problemWith(one, other, seenPairs);
            if (problem.isPresent()) {
                problems.add("travelTimes[" + i + "]", problem.get());
            } else {
                seenPairs.add(Set.of(one.getId(), other.getId()));
                resolved.add(new RegionPairInput(one, other, entry.minutes()));
            }
        }
        return resolved;
    }

    /**
     * Tells what is wrong with one pair, if anything. Changes nothing.
     *
     * @param one the first region, {@code null} if the id is unknown
     * @param other the second region, {@code null} if the id is unknown
     * @param seenPairs the valid pairs of the entries before this one
     */
    private static Optional<ProblemCode> problemWith(Region one, Region other,
            Set<Set<Long>> seenPairs) {
        if (one == null || other == null) {
            return Optional.of(ProblemCode.UNKNOWN_REGION);
        }
        if (one.getId().equals(other.getId())) {
            return Optional.of(ProblemCode.SAME_REGION);
        }
        if (seenPairs.contains(Set.of(one.getId(), other.getId()))) {
            return Optional.of(ProblemCode.DUPLICATE);
        }
        return Optional.empty();
    }
}
