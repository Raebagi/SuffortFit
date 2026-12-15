package com.daelim.supportfit.program;

import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class OfficialNoticeController {
    private final OfficialNoticeCatalog catalog;

    OfficialNoticeController(OfficialNoticeCatalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/api/v1/official-notices/versions/{versionId}")
    public OfficialNoticeCatalog.Detail detail(@PathVariable UUID versionId) {
        return catalog.detail(versionId);
    }

    @GetMapping("/api/v1/official-notices")
    public List<OfficialNoticeCatalog.Notice> notices() {
        return catalog.notices();
    }
}
