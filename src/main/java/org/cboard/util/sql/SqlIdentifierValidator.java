package org.cboard.util.sql;

import org.apache.commons.lang3.StringUtils;

import java.util.regex.Pattern;

/**
 * Allow-list validator for SQL identifiers that are interpolated into a query
 * (column names, dimension names, etc.).
 *
 * <p>Do not use a blacklist here: a column name is a single identifier, never a
 * SQL expression. Anything containing whitespace, quotes, commas, parentheses,
 * semicolons or comments is rejected before it reaches the driver.</p>
 */
public final class SqlIdentifierValidator {

    private static final int MAX_LENGTH = 256;

    /**
     * One to three dot-separated identifiers. Unicode letters are allowed so
     * databases with non-ASCII column names keep working; SQL syntax characters
     * are not.
     */
    private static final Pattern SAFE_IDENTIFIER = Pattern.compile(
            "^[\\p{L}_][\\p{L}\\p{N}_$]*(\\.[\\p{L}_][\\p{L}\\p{N}_$]*){0,2}$");

    private SqlIdentifierValidator() {
    }

    public static String validate(String identifier, String fieldName) {
        if (StringUtils.isBlank(identifier)) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
        if (identifier.length() > MAX_LENGTH) {
            throw new IllegalArgumentException(fieldName + " is too long");
        }
        if (!SAFE_IDENTIFIER.matcher(identifier).matches()) {
            throw new IllegalArgumentException("Invalid SQL identifier for " + fieldName);
        }
        return identifier;
    }

    public static boolean isSafe(String identifier) {
        return StringUtils.isNotBlank(identifier)
                && identifier.length() <= MAX_LENGTH
                && SAFE_IDENTIFIER.matcher(identifier).matches();
    }
}
