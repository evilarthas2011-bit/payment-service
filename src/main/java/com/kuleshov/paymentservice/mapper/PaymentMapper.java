package com.kuleshov.paymentservice.mapper;

import com.kuleshov.paymentservice.dto.PaymentRequest;
import com.kuleshov.paymentservice.dto.PaymentResponse;
import com.kuleshov.paymentservice.entity.Payment;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface PaymentMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "userId", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "timestamp", ignore = true)
    Payment toEntity(PaymentRequest request);

    PaymentResponse toResponse(Payment payment);
}
