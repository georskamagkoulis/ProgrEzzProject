package gr.skam.tutor.entity;

/** School grade of a student, from the first year of gymnasio to the last year of lykeio. */
public enum Grade {

    /** Α΄ Γυμνασίου. */
    GYM_A,
    /** Β΄ Γυμνασίου. */
    GYM_B,
    /** Γ΄ Γυμνασίου. */
    GYM_C,
    /** Α΄ Λυκείου. */
    LYK_A,
    /** Β΄ Λυκείου. */
    LYK_B,
    /** Γ΄ Λυκείου: the national exams year. */
    LYK_C;

    /**
     * Tells whether this is the year of the national exams, whose students' preferences weigh
     * more than other grades' (the third weight of the objective).
     *
     * @return {@code true} only for Γ΄ Λυκείου
     */
    public boolean isExamYear() {
        return this == LYK_C;
    }
}
