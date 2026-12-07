package com.spotroute.dto.response;

import java.util.List;

public record PagedBookingsResponse(List<BookingResponse> items, int page, int limit, long total) {
}
