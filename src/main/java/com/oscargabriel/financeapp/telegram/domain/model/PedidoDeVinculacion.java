package com.oscargabriel.financeapp.telegram.domain.model;

/**
 * El pedido de vinculacion que un chat abrio con su enlace (FIN-206): el usuario que lo pidio, su phone de ahora y si
 * ese phone sigue en la lista de admitidos.
 */
public record PedidoDeVinculacion(UsuarioDelBot usuario, String phone, boolean admitido) {

    /** El telefono no va a los logs. */
    @Override
    public String toString() {
        return "PedidoDeVinculacion[usuario=" + usuario.id() + ", phone=***, admitido=" + admitido + "]";
    }
}
