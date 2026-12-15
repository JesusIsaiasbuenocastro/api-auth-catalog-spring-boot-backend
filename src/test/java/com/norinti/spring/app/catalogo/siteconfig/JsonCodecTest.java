package com.norinti.spring.app.catalogo.siteconfig;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import com.norinti.spring.app.catalogo.siteconfig.api.dto.SiteConfigDto;
import com.norinti.spring.app.catalogo.siteconfig.infrastructure.JsonCodec;

class JsonCodecTest {

    final JsonCodec codec = new JsonCodec();

    @Test
    void legacyPasswordFieldFromThePrototypeIsDroppedAndNeverStored() {
        String legacy = "{\"cfg\":{\"name\":\"Decolors\",\"pass\":\"admin123\"},\"why\":[],\"cats\":[],\"items\":[],\"extra\":1}";

        SiteConfigDto dto = codec.fromJson(legacy, SiteConfigDto.class);
        String stored = codec.toJson(dto);

        assertThat(stored).doesNotContain("admin123").doesNotContain("pass").doesNotContain("extra");
        assertThat(dto.cfg().name()).isEqualTo("Decolors");
    }

    @Test
    void exampleFileRoundTripsWithoutLosingData() throws Exception {
        String example = Files.readString(Path.of("docs/ejemplo-site-config.json"), StandardCharsets.UTF_8);

        SiteConfigDto dto = codec.fromJson(example, SiteConfigDto.class);
        SiteConfigDto again = codec.fromJson(codec.toJson(dto), SiteConfigDto.class);

        assertThat(dto.cats()).hasSize(4);
        assertThat(dto.items()).hasSize(7);
        assertThat(dto.items().get(0).price()).isEqualByComparingTo("1800");
        assertThat(again).isEqualTo(dto);
    }
}
