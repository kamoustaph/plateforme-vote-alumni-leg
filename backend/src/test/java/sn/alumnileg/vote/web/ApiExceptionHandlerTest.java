package sn.alumnileg.vote.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

class ApiExceptionHandlerTest {

    @Test
    void fichierTropVolumineux() {
        var r = new ApiExceptionHandler().tooLarge(new MaxUploadSizeExceededException(7 * 1024 * 1024));
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.CONTENT_TOO_LARGE);
        assertThat(r.getBody().code()).isEqualTo("TOO_LARGE");
        assertThat(r.getBody().message()).contains("7 Mo");
    }
}
