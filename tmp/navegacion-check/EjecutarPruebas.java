import org.junit.platform.launcher.core.*;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;
public class EjecutarPruebas {
public static void main(String[] args) {
var resumen = new SummaryGeneratingListener(); var launcher = LauncherFactory.create();
launcher.registerTestExecutionListeners(resumen);
launcher.execute(LauncherDiscoveryRequestBuilder.request().selectors(selectClass("ar.utn.donatrack.frontend.comun.clientes.ApiClientReintentosTest"),selectClass("ar.utn.donatrack.frontend.comun.controller.NavegacionRapidaTest"),selectClass("ar.utn.donatrack.frontend.incentivos.controller.RankingsParalelosTest")).build());
resumen.getSummary().printTo(new java.io.PrintWriter(System.out)); resumen.getSummary().printFailuresTo(new java.io.PrintWriter(System.out));
if(resumen.getSummary().getTestsFailedCount()>0) System.exit(1);
}}
