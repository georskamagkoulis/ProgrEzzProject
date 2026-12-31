package gr.skam.tutor.exception;

/** Thrown when a teacher removes a region that something still needs. Mapped to HTTP 409. */
public class RegionInUseException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    // Not serialized: exceptions here never leave the process.
    private final transient RegionUse use;

    /**
     * Creates the exception.
     *
     * @param regionId the region, for the log
     * @param use what needs it, for the teacher; its names never go in the message
     */
    public RegionInUseException(Long regionId, RegionUse use) {
        super("Region " + regionId + " is still in use");
        this.use = use;
    }

    /**
     * Returns what needs the region.
     *
     * @return the students, and whether the school, a timetable or the form need it
     */
    public RegionUse getUse() {
        return use;
    }
}
