package pt.tyremon.obd;

/** Erro de protocolo: o adaptador ou a centralina responderam com algo inutilizável. */
public class ObdException extends Exception {
    public ObdException(String msg) {
        super(msg);
    }
}
