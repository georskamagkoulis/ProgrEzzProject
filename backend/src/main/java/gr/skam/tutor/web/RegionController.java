package gr.skam.tutor.web;

import java.util.List;

import gr.skam.tutor.dto.OwnRegion;
import gr.skam.tutor.dto.RegionInput;
import gr.skam.tutor.dto.RegionOption;
import gr.skam.tutor.dto.SignedInTeacher;
import gr.skam.tutor.service.RegionService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The regions a teacher works in. */
@RestController
@RequestMapping("/api/regions")
class RegionController {

    private final RegionService regions;

    RegionController(RegionService regions) {
        this.regions = regions;
    }

    @GetMapping
    List<OwnRegion> list(@AuthenticationPrincipal SignedInTeacher teacher) {
        return regions.regions(teacher.teacherId());
    }

    /** The ready regions, the same for every teacher, to suggest while the teacher types. */
    @GetMapping("/ready")
    List<RegionOption> ready() {
        return regions.ready();
    }

    /** Adds by name; answers with the ready region if there is one with that name. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    OwnRegion add(@AuthenticationPrincipal SignedInTeacher teacher,
            @RequestBody RegionInput input) {
        return regions.add(teacher.teacherId(), input);
    }

    @PutMapping("/{regionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void rename(@AuthenticationPrincipal SignedInTeacher teacher, @PathVariable Long regionId,
            @RequestBody RegionInput input) {
        regions.rename(teacher.teacherId(), regionId, input);
    }

    /** 409 while something needs it; the answer says what. */
    @DeleteMapping("/{regionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@AuthenticationPrincipal SignedInTeacher teacher, @PathVariable Long regionId) {
        regions.remove(teacher.teacherId(), regionId);
    }
}
