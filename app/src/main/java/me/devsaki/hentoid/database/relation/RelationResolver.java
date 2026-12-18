package me.devsaki.hentoid.database.relation;

import java.util.List;

/**
 * Bridge between the relation holders ({@link ToOne}, {@link ToMany}) and the database.
 * <p>
 * Implemented by the database layer and registered through {@link Relations#setResolver}.
 */
public interface RelationResolver {
    /** @return database ID of the given entity; 0 if it has never been stored */
    long idOf(Object entity);

    /** @return entity of the given type and ID, or null if it doesn't exist */
    <T> T get(Class<T> type, long id);

    /** @return all targets of the given to-many relation for the given owner ID */
    <T> List<T> getMany(String relation, long ownerId, Class<T> type);

    /** Store the given entity, including its pending relation changes */
    void put(Object entity);

    /** Store the pending changes of the given to-many relation of the given owner */
    void applyToMany(Object owner, ToMany<?> relation);
}
