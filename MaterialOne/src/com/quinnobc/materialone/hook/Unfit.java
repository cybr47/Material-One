package com.quinnobc.materialone.hook;

/** Something this version of One UI does in another way, so a part of the module can't work here. That's known, and not an error. */
final class Unfit extends RuntimeException {
    Unfit(String message) { super(message); }
}
