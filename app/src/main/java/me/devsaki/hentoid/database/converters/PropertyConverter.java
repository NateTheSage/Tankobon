package me.devsaki.hentoid.database.converters;

/**
 * Converts an entity property to and from its database representation.
 * <p>
 * Same contract as the former ObjectBox PropertyConverter, so that existing converters
 * can be used as-is; Room calls them through {@link RoomConverters}.
 */
public interface PropertyConverter<P, D> {
    P convertToEntityProperty(D databaseValue);

    D convertToDatabaseValue(P entityProperty);
}
