package com.daelim.supportfit.program;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ansan-notices")
class AnsanIndexController {
    private final AnsanNoticeIndex index;
    AnsanIndexController(AnsanNoticeIndex index) { this.index = index; }

    @GetMapping
    AnsanNoticeIndex.Page search(@RequestParam(defaultValue = "") @Size(max = 80) String query,
                                 @RequestParam(required = false) AnsanNoticeIndex.Board board,
                                 @RequestParam(defaultValue = "1") @Min(1) int page,
                                 @RequestParam(defaultValue = "false") boolean candidatesOnly,
                                 @RequestParam(required = false) AnsanNoticeIndex.Topic topic) {
        return index.search(query, board, page, 10, candidatesOnly, topic);
    }

    @GetMapping("/coverage")
    List<AnsanNoticeIndex.Coverage> coverage() { return index.coverage(); }
}
