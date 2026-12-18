package me.devsaki.hentoid.database.relation;

import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

/**
 * To-one relation, API-compatible with the subset of ObjectBox's ToOne used by the app.
 * <p>
 * The target ID is stored in a regular column of the owner entity, read and written
 * through the given accessors. The target entity is loaded lazily from the database.
 * <p>
 * Written in Java on purpose : {@link #getTarget()} is seen by Kotlin as a platform type,
 * as it was with ObjectBox, so that existing call sites keep compiling unchanged.
 */
public class ToOne<T> {
    private final Object owner;
    private final Class<T> targetType;
    private final LongSupplier idGetter;
    private final LongConsumer idSetter;

    // Cached target; valid while resolvedId == current target ID
    private T target = null;
    private long resolvedId = -1;

    public ToOne(Object owner, Class<T> targetType, LongSupplier idGetter, LongConsumer idSetter) {
        this.owner = owner;
        this.targetType = targetType;
        this.idGetter = idGetter;
        this.idSetter = idSetter;
    }

    public long getTargetId() {
        return idGetter.getAsLong();
    }

    /**
     * Set the ID of the target; the cached target is dropped if it doesn't match.
     */
    public void setTargetId(long targetId) {
        idSetter.accept(targetId);
        if (targetId != resolvedId) {
            target = null;
            resolvedId = -1;
        }
    }

    public T getTarget() {
        long id = getTargetId();
        if (id == resolvedId) return target;
        if (0 == id) {
            // Nothing linked; keep a target that hasn't been stored yet
            if (target != null && Relations.idOf(target) == 0) return target;
            return null;
        }
        target = Relations.resolver().get(targetType, id);
        resolvedId = id;
        return target;
    }

    public void setTarget(T newTarget) {
        long id = Relations.idOf(newTarget);
        target = newTarget;
        resolvedId = id;
        idSetter.accept(id);
    }

    /**
     * Set the target and store the owner (and the target if it is new)
     */
    public void setAndPutTarget(T newTarget) {
        setTarget(newTarget);
        Relations.resolver().put(owner);
    }

    public boolean isNull() {
        return 0 == getTargetId() && null == target;
    }

    public boolean isResolved() {
        return resolvedId == getTargetId();
    }

    public boolean isResolvedAndNotNull() {
        return isResolved() && target != null;
    }

    /**
     * Called by the database before storing the owner : stores the target if it is new,
     * and syncs the target ID with it.
     */
    public void internalPrepareForPut() {
        if (null == target) return;
        long id = Relations.idOf(target);
        if (0 == id) {
            Relations.resolver().put(target);
            id = Relations.idOf(target);
        }
        if (id != getTargetId() && (resolvedId == getTargetId() || 0 == resolvedId)) {
            idSetter.accept(id);
        }
        resolvedId = getTargetId();
    }
}
