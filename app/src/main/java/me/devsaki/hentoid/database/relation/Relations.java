package me.devsaki.hentoid.database.relation;

/**
 * Holds the {@link RelationResolver} used by every relation.
 */
public final class Relations {
    private static volatile RelationResolver resolver;

    private Relations() {
    }

    public static void setResolver(RelationResolver r) {
        resolver = r;
    }

    static RelationResolver resolver() {
        RelationResolver r = resolver;
        if (null == r) throw new IllegalStateException("No relation resolver registered");
        return r;
    }

    static long idOf(Object entity) {
        return (null == entity) ? 0 : resolver().idOf(entity);
    }
}
