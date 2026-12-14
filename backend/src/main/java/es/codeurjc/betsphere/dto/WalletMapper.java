package es.codeurjc.betsphere.dto;

import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import es.codeurjc.betsphere.model.User;
import es.codeurjc.betsphere.model.WalletMovement;

@Mapper(componentModel = "spring")
public interface WalletMapper {
    WalletMovementDTO toDTO(WalletMovement movement);

    @Mapping(target = "balance", source = "virtualBalance")
    WalletBalanceDTO toBalanceDTO(User user);

    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "amount", source = "amount")
    @Mapping(target = "reference", source = "reference")
    @Mapping(target = "type", constant = "TEST_CREDIT")
    WalletMovement toEntity(WalletCreditDTO dto);
}
