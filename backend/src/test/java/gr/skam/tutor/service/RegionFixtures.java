package gr.skam.tutor.service;

import gr.skam.tutor.repository.RegionRepository;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Gives test teachers regions to work in. */
@TestComponent
class RegionFixtures {

    private final RegionRepository regions;
    private final JdbcClient jdbc;

    RegionFixtures(RegionRepository regions, JdbcClient jdbc) {
        this.regions = regions;
        this.jdbc = jdbc;
    }

    /** Lets the teacher work in every ready region, in one statement. */
    void chooseAllReady(Long teacherId) {
        jdbc.sql("""
                insert into teacher_region (teacher_id, region_id)
                select :teacher, id from region where teacher_id is null
                """).param("teacher", teacherId).update();
    }

    /** The id of a ready region. */
    Long id(String name) {
        return regions.findByName(name).orElseThrow().getId();
    }
}
