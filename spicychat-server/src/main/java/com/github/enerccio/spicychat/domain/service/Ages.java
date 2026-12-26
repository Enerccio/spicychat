package com.github.enerccio.spicychat.domain.service;


/** The ages of personas and of the user's profiles: whole years, 18 or more. */
public final class Ages {

    public static final int LEAST = 18;
    public static final int MOST = 100_000;

    private Ages() {
    }

    /** The age is under {@link #LEAST}. */
    public static final class UnderageException extends IllegalArgumentException {
        public UnderageException() {
            super("Everyone in SpicyChat is an adult: the age is " + LEAST + " or more");
        }
    }

    /** @param age null when it is not given, which is fine */
    public static void check(Integer age) {
        if (age == null) {
            return;
        }
        if (age < LEAST) {
            throw new UnderageException();
        }
        if (age > MOST) {
            throw new IllegalArgumentException("The age is " + MOST + " at most");
        }
    }
}
