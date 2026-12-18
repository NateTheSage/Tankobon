package me.devsaki.hentoid.database.relation;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * To-many relation, API-compatible with the subset of ObjectBox's ToMany used by the app.
 * <p>
 * Behaves as a list that is loaded lazily from the database the first time it is accessed
 * (if its owner is stored). Additions and removals are tracked, and written to the database
 * when the owner is stored (or when {@link #applyChangesToDb()} is called) :
 * - backlinks (one-to-many) : the to-one ID of added targets is set to the owner, the one of
 * removed targets is reset to 0; targets aren't deleted
 * - standalone (many-to-many) : links are added/removed in a join table
 */
public class ToMany<T> extends AbstractList<T> {
    private final Object owner;
    private final String relation;
    private final Class<T> targetType;

    private List<T> entities = null;
    // Keyed by identity, kept in insertion order so that new targets are stored in list order
    private final Map<IdentityKey, T> added = new LinkedHashMap<>();
    private final Map<IdentityKey, T> removed = new LinkedHashMap<>();

    private static final class IdentityKey {
        private final Object o;

        IdentityKey(Object o) {
            this.o = o;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(o);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof IdentityKey && ((IdentityKey) other).o == o;
        }
    }

    public ToMany(Object owner, String relation, Class<T> targetType) {
        this.owner = owner;
        this.relation = relation;
        this.targetType = targetType;
    }

    private synchronized List<T> ensureEntities() {
        if (null == entities) {
            long ownerId = Relations.idOf(owner);
            if (0 == ownerId) entities = new ArrayList<>();
            else entities = new ArrayList<>(Relations.resolver().getMany(relation, ownerId, targetType));
        }
        return entities;
    }

    private void trackAdd(T entity) {
        IdentityKey key = new IdentityKey(entity);
        if (null == removed.remove(key)) added.put(key, entity);
    }

    private void trackRemove(T entity) {
        IdentityKey key = new IdentityKey(entity);
        if (null == added.remove(key)) removed.put(key, entity);
    }

    @Override
    public T get(int index) {
        return ensureEntities().get(index);
    }

    @Override
    public int size() {
        return ensureEntities().size();
    }

    @Override
    public synchronized void add(int index, T element) {
        ensureEntities().add(index, element);
        trackAdd(element);
        modCount++;
    }

    @Override
    public synchronized T remove(int index) {
        T result = ensureEntities().remove(index);
        trackRemove(result);
        modCount++;
        return result;
    }

    @Override
    public synchronized T set(int index, T element) {
        T result = ensureEntities().set(index, element);
        if (result != element) {
            trackRemove(result);
            trackAdd(element);
        }
        return result;
    }

    public String getRelation() {
        return relation;
    }

    public Class<T> getTargetType() {
        return targetType;
    }

    public boolean isResolved() {
        return entities != null;
    }

    /**
     * Drop the loaded targets and pending changes; next access reloads from the database
     */
    public synchronized void reset() {
        entities = null;
        added.clear();
        removed.clear();
    }

    /**
     * Store pending changes now, without storing the owner
     */
    public void applyChangesToDb() {
        Relations.resolver().applyToMany(owner, this);
    }

    // == Database-side API

    public synchronized boolean internalHasPendingChanges() {
        return !added.isEmpty() || !removed.isEmpty();
    }

    public synchronized List<T> internalGetAdded() {
        return added.isEmpty() ? Collections.emptyList() : new ArrayList<>(added.values());
    }

    public synchronized List<T> internalGetRemoved() {
        return removed.isEmpty() ? Collections.emptyList() : new ArrayList<>(removed.values());
    }

    public synchronized void internalClearPendingChanges() {
        added.clear();
        removed.clear();
    }
}
