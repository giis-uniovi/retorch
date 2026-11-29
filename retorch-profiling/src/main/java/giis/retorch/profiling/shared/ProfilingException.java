/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.shared;

/** Unchecked exception for the errors of the profiling module that the caller cannot recover from. */
public class ProfilingException extends RuntimeException {
    private static final long serialVersionUID = 4617038297524619335L;

    public ProfilingException(Throwable cause) {
        super(cause);
    }

    public ProfilingException(String message) {
        super(message);
    }

    public ProfilingException(String message, Throwable cause) {
        super(message + (cause == null ? "" : ". Caused by: " + cause.toString()), cause);
    }
}
