package sn.alumnileg.vote.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import sn.alumnileg.vote.service.CandidateService.Photo;

class CandidatePhotoTest {

    @Test
    void egaliteSurLeContenuDeLaPhoto() {
        Photo a = new Photo(new byte[] {1, 2, 3}, "image/jpeg", 2);
        Photo b = new Photo(new byte[] {1, 2, 3}, "image/jpeg", 2);
        assertThat(a).isEqualTo(b).hasSameHashCodeAs(b);
        assertThat(a).isNotEqualTo(new Photo(new byte[] {1, 2, 4}, "image/jpeg", 2));
        assertThat(a).isNotEqualTo(new Photo(new byte[] {1, 2, 3}, "image/jpeg", 3));
        assertThat(a).isNotEqualTo("autre chose");
        assertThat(a.toString()).isEqualTo("Photo[image/jpeg, 3 octets, version 2]");
        assertThat(new Photo(null, null, 0).toString()).contains("0 octets");
    }
}
