package MEDISIUM;

public interface OtpDelivery {
    void deliver(String username, String code);

    /** Deliver a code to an address that is not yet associated with a saved account. */
    void deliverToEmailAddress(String emailAddress, String code);

    boolean isConsoleEnabled();
}
