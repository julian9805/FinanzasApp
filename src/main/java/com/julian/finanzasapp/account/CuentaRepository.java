package com.julian.finanzasapp.account;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CuentaRepository extends JpaRepository<Cuenta, Long> {

    void deleteByUsuarioId(Long usuarioId);

    List<Cuenta> findByUsuarioId(Long usuarioId);

    Optional<Cuenta> findByIdAndUsuarioId(Long id, Long usuarioId);
}
