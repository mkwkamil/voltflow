package pl.voltflow.infrastructure.adapter.out.persistence;

import io.vavr.control.Either;
import io.vavr.control.Try;
import org.springframework.transaction.support.TransactionTemplate;
import pl.voltflow.domain.model.common.DomainError;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Helpers shared by the PostgreSQL adapters and mappers.
 */
public final class PersistenceSupport {

    /** {@code source} of every {@link DomainError.ExternalDataError} produced by the persistence layer. */
    public static final String SOURCE = "POSTGRESQL";

    private PersistenceSupport() {
    }

    public static DomainError databaseError(String message) {
        return new DomainError.ExternalDataError(SOURCE, message);
    }

    /**
     * Runs {@code work} in a transaction <em>inside</em> a Vavr {@link Try}: when the database fails, the
     * transaction is rolled back first and only then the exception becomes
     * {@code Either.left(ExternalDataError("POSTGRESQL", "Failed to <operation>: ..."))}.
     *
     * <p>(With {@code @Transactional} on the adapter method, catching the exception inside would leave the
     * transaction rollback-only and Spring would throw {@code UnexpectedRollbackException} past the Either.)
     */
    public static <T> Either<DomainError, T> inTransaction(
            TransactionTemplate transaction,
            String operation,
            Supplier<Either<DomainError, T>> work
    ) {
        return Try.of(() -> transaction.execute(status -> work.get()))
                .toEither()
                .mapLeft(error -> databaseError("Failed to %s: %s".formatted(operation, error.getMessage())))
                .flatMap(result -> result);
    }

    /**
     * Maps every entity to the domain; the first mapping error wins.
     */
    public static <E, T> Either<DomainError, List<T>> mapAll(
            Iterable<E> entities,
            Function<E, Either<DomainError, T>> toDomain
    ) {
        return Either.sequenceRight(io.vavr.collection.List.ofAll(entities).map(toDomain))
                .map(values -> List.copyOf(values.toJavaList()));
    }
}
