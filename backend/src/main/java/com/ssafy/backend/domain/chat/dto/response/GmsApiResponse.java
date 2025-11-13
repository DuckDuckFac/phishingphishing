//package com.ssafy.backend.domain.chat.dto.response;
//
//import com.fasterxml.jackson.annotation.JsonProperty;
//import com.ssafy.backend.domain.chat.dto.Message;
//import java.util.List;
//
//public record GmsApiResponse(List<Choice> choices) {
//
//    public record Choice(
//            Message message,
//            @JsonProperty("finish_reason") String finishReason,
//            int index
//    ) {}
//}
