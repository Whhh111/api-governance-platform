package com.gov.platform.controller;

import com.gov.platform.common.Result;
import com.gov.platform.entity.Team;
import com.gov.platform.mapper.TeamMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/teams")
@RequiredArgsConstructor
public class TeamController {
    private final TeamMapper mapper;

    @GetMapping
    public Result<List<Team>> list() {
        return Result.ok(mapper.selectList(null));
    }
}
