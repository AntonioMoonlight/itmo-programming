package common;

import java.io.Serializable;
import java.util.Collection;

/**
 * Represents a response that can be sent from server to client
 */
public class Response implements Serializable {
    private final boolean success;
    private final String message;
    private final Collection<MusicBand> data; // For commands that return collection data
    private final boolean authenticationRequired; // Whether user needs to authenticate

    public Response(boolean success, String message) {
        this.success = success;
        this.message = message;
        this.data = null;
        this.authenticationRequired = false;
    }

    public Response(boolean success, String message, Collection<MusicBand> data) {
        this.success = success;
        this.message = message;
        this.data = data;
        this.authenticationRequired = false;
    }

    public Response(boolean success, String message, boolean authenticationRequired) {
        this.success = success;
        this.message = message;
        this.data = null;
        this.authenticationRequired = authenticationRequired;
    }

    public boolean isSuccess() {
        return success;
    }

    public String getMessage() {
        return message;
    }

    public Collection<MusicBand> getData() {
        return data;
    }

    public boolean isAuthenticationRequired() {
        return authenticationRequired;
    }

    @Override
    public String toString() {
        return "Response{" +
                "success=" + success +
                ", message='" + message + '\'' +
                ", data=" + (data != null ? data.size() + " items" : "null") +
                '}';
    }
}