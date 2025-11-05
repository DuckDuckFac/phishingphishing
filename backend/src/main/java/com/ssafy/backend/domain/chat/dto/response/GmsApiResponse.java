package com.ssafy.backend.domain.chat.dto.response;
import com.ssafy.backend.domain.chat.dto.Choice;

import java.util.List;

public record GmsApiResponse(List<Choice> choices) {}
