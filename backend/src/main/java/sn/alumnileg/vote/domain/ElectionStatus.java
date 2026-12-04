package sn.alumnileg.vote.domain;

public enum ElectionStatus {
    /** Paramétrage : dates non programmées. */
    PREPARATION,
    /** Ouverture programmée, scrutin pas encore ouvert. */
    PROGRAMME,
    /** Scrutin ouvert. */
    OUVERT,
    /** Scrutin clos (automatiquement ou manuellement). */
    CLOS
}
