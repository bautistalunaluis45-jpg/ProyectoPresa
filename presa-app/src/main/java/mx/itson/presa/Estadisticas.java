package mx.itson.presa;

import java.util.List;

/**
 * Calcula las estadisticas de un conjunto de lecturas.
 */
public class Estadisticas {

    public final int total;
    public final double nivelMin, nivelMax, nivelProm;
    public final double tempMin, tempMax, tempProm;
    public final int lecturasDesague, lecturasTempAlta;
    public final int eventosDesague, eventosTempAlta;

    public Estadisticas(List<Lectura> lecturas) {
        total = lecturas.size();

        double nMin = Double.MAX_VALUE, nMax = -Double.MAX_VALUE, nSuma = 0;
        double tMin = Double.MAX_VALUE, tMax = -Double.MAX_VALUE, tSuma = 0;
        int lDes = 0, lTemp = 0, eDes = 0, eTemp = 0;
        boolean desAnterior = false, tempAnterior = false;

        for (Lectura l : lecturas) {
            nMin = Math.min(nMin, l.nivel());
            nMax = Math.max(nMax, l.nivel());
            nSuma += l.nivel();
            tMin = Math.min(tMin, l.temperatura());
            tMax = Math.max(tMax, l.temperatura());
            tSuma += l.temperatura();

            if (l.desaguando()) {
                lDes++;
                if (!desAnterior) eDes++;          // inicio de un evento de desague
            }
            if (l.tempAlta()) {
                lTemp++;
                if (!tempAnterior) eTemp++;        // inicio de un evento de temperatura alta
            }
            desAnterior = l.desaguando();
            tempAnterior = l.tempAlta();
        }

        boolean vacio = total == 0;
        nivelMin = vacio ? 0 : nMin;
        nivelMax = vacio ? 0 : nMax;
        nivelProm = vacio ? 0 : nSuma / total;
        tempMin = vacio ? 0 : tMin;
        tempMax = vacio ? 0 : tMax;
        tempProm = vacio ? 0 : tSuma / total;
        lecturasDesague = lDes;
        lecturasTempAlta = lTemp;
        eventosDesague = eDes;
        eventosTempAlta = eTemp;
    }

    public double porcentaje(int parte) {
        return total == 0 ? 0 : parte * 100.0 / total;
    }
}
