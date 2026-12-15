/* DonaTrack · comportamiento del cliente liviano (sin frameworks). */
(function () {
  'use strict';

  var UMBRAL_CARGA_MS = 300; // Entrega 6: indicador de carga si la espera supera 300 ms

  // ---- indicador de carga global -------------------------------------------------
  var capa = document.getElementById('cargando');
  var temporizador = null;

  function mostrarCarga() {
    if (!capa) return;
    temporizador = setTimeout(function () {
      capa.classList.add('visible');
      capa.setAttribute('aria-busy', 'true');
    }, UMBRAL_CARGA_MS);
  }
  function ocultarCarga() {
    clearTimeout(temporizador);
    if (capa) { capa.classList.remove('visible'); capa.removeAttribute('aria-busy'); }
  }
  // Al restaurar una página, también recuperamos los botones de envío.
  window.addEventListener('pageshow', function () {
    ocultarCarga();
    document.querySelectorAll('form[data-carga] button[type="submit"][data-texto]').forEach(function (boton) {
      boton.textContent = boton.dataset.texto;
      boton.disabled = false;
      boton.removeAttribute('aria-busy');
      delete boton.dataset.texto;
    });
  });

  // ---- formularios: evitar doble envío y mostrar progreso ---------------------------
  document.querySelectorAll('form[data-carga]').forEach(function (form) {
    form.addEventListener('submit', function () {
      if (!form.checkValidity()) return;
      var boton = form.querySelector('button[type="submit"]');
      if (boton) {
        boton.setAttribute('aria-busy', 'true');
        boton.dataset.texto = boton.textContent;
        boton.textContent = boton.dataset.cargando || 'Enviando…';
        setTimeout(function () { boton.disabled = true; }, 0); // después de que el navegador arme el envío
      }
      mostrarCarga();
    });
  });

  var registroGoogle = document.getElementById('registro-google');
  var tipoDonante = document.getElementById('tipoDonante');
  if (registroGoogle && tipoDonante) {
    function actualizarEnlaceGoogle() {
      var url = new URL(registroGoogle.href);
      url.searchParams.set('tipoDonante', tipoDonante.value);
      registroGoogle.href = url.href;
    }

    tipoDonante.addEventListener('change', actualizarEnlaceGoogle);
    window.addEventListener('pageshow', actualizarEnlaceGoogle);
    actualizarEnlaceGoogle();
  }

  // ---- insignias: guardar la visibilidad sin recargar el panel -----------------------
  var insigniasVisibles = document.querySelector('[data-insignias-visibles]');
  document.querySelectorAll('form[data-visibilidad-insignia]').forEach(function (form) {
    var fila = form.closest('li');
    var nombre = fila.querySelector('.item-titulo').textContent;
    var estado = fila.querySelector('[data-estado-insignia]');
    var aviso = fila.querySelector('[data-aviso-insignia]');
    var boton = form.querySelector('button');
    var tachado = boton.querySelector('[data-ojito-tachado]');
    var campoVisible = form.elements.namedItem('visible');
    var insignia = insigniasVisibles.querySelector('[data-insignia-id="' + form.dataset.visibilidadInsignia + '"]');
    var guardando = false;

    form.addEventListener('submit', async function (evento) {
      evento.preventDefault();
      if (guardando) return;
      var visible = campoVisible.value === 'true';
      guardando = true;
      boton.setAttribute('aria-disabled', 'true');
      aviso.textContent = 'Guardando…';
      try {
        var respuesta = await fetch(form.action, {
          method: 'POST',
          headers: { 'X-Actualizar-Insignia': 'true' },
          body: new URLSearchParams(new FormData(form)),
          redirect: 'manual'
        });
        if (respuesta.type === 'opaqueredirect' || respuesta.status === 401) {
          aviso.textContent = 'Recargá la página y volvé a intentarlo.';
          return;
        }
        if (respuesta.status !== 204) {
          var tipo = respuesta.headers.get('Content-Type') || '';
          var error = tipo.includes('application/json') ? await respuesta.json() : null;
          aviso.textContent = error?.mensaje || 'No pudimos confirmar el cambio. Volvé a intentarlo.';
          return;
        }

        campoVisible.value = String(!visible);
        estado.textContent = visible ? 'Visible en el perfil' : 'Oculta en el perfil';
        var accion = visible ? 'Ocultar' : 'Mostrar';
        boton.setAttribute('aria-label', accion + ' insignia ' + nombre);
        boton.title = accion + ' insignia';
        tachado.setAttribute('visibility', visible ? 'hidden' : 'visible');
        insignia.hidden = !visible;
        insigniasVisibles.hidden = !insigniasVisibles.querySelector('[data-insignia-id]:not([hidden])');
        aviso.textContent = '';
      } catch {
        aviso.textContent = 'No pudimos confirmar el cambio. Volvé a intentarlo.';
      } finally {
        guardando = false;
        boton.removeAttribute('aria-disabled');
      }
    });
  });

  // ---- navegación entre pantallas: mismo indicador --------------------------------
  document.querySelectorAll('a[data-carga]').forEach(function (a) {
    a.addEventListener('click', function (e) {
      if (e.ctrlKey || e.metaKey || e.shiftKey || e.button !== 0) return;
      mostrarCarga();
    });
  });

  // ---- toasts: se cierran solos (los de error quedan más tiempo) ----------------------
  document.querySelectorAll('.toast').forEach(function (t) {
    var ms = t.classList.contains('toast-error') ? 9000 : 5500;
    var id = setTimeout(function () { t.remove(); }, ms);
    t.addEventListener('mouseenter', function () { clearTimeout(id); });
    var cerrar = t.querySelector('.cerrar');
    if (cerrar) cerrar.addEventListener('click', function () { t.remove(); });
  });

  // ---- banners descartables (tips de onboarding): recuerdan que ya se cerraron ----
  document.querySelectorAll('.banner[data-descartable]').forEach(function (b) {
    var clave = 'donatrack.banner.' + b.dataset.descartable;
    try { if (localStorage.getItem(clave)) { b.hidden = true; return; } } catch (e) { /* sin storage: se muestra siempre */ }
    var cerrar = b.querySelector('.cerrar');
    if (cerrar) cerrar.addEventListener('click', function () {
      b.hidden = true;
      try { localStorage.setItem(clave, '1'); } catch (e) { /* ignorado */ }
    });
  });

  // ---- modales de confirmación (elemento <dialog>: foco atrapado y Esc de fábrica) ----
  document.querySelectorAll('[data-modal]').forEach(function (disparador) {
    var dialogo = document.getElementById(disparador.dataset.modal);
    if (!dialogo || typeof dialogo.showModal !== 'function') return;
    disparador.addEventListener('click', function (e) {
      e.preventDefault();
      var destino = dialogo.querySelector('form');
      if (destino && disparador.dataset.accion) destino.setAttribute('action', disparador.dataset.accion);
      var detalle = dialogo.querySelector('[data-detalle]');
      if (detalle && disparador.dataset.detalle) detalle.textContent = disparador.dataset.detalle;
      dialogo.showModal();
      var cancelar = dialogo.querySelector('[data-cancelar]');
      if (cancelar) cancelar.focus();
    });
    dialogo.querySelectorAll('[data-cancelar]').forEach(function (b) {
      b.addEventListener('click', function () { dialogo.close(); disparador.focus(); });
    });
  });

  // ---- campos condicionales (necesidad recurrente → periodicidad) ----------------
  // Los bienes de una donación se resuelven dentro de su bloque: cada grupo de radios es independiente.
  document.querySelectorAll('[data-muestra-si]').forEach(function (bloque) {
    if (bloque.closest('[data-bien]')) return;
    var partes = bloque.dataset.muestraSi.split('=');
    var radios = document.querySelectorAll('input[name="' + partes[0] + '"]');
    function actualizar() {
      var elegido = document.querySelector('input[name="' + partes[0] + '"]:checked');
      var visible = elegido && elegido.value === partes[1];
      bloque.hidden = !visible;
      bloque.querySelectorAll('select,input,textarea').forEach(function (c) { c.disabled = !visible; });
    }
    radios.forEach(function (r) { r.addEventListener('change', actualizar); });
    actualizar();
  });

  // ---- desplegables: si la dirección apunta a uno (o a algo adentro), se abre ----
  // Ej.: al volver con un error de "Repartir", la página va a #dividir y el formulario
  // tiene que quedar a la vista.
  document.querySelectorAll('[data-cancelar-estado]').forEach(function (boton) {
    boton.addEventListener('click', function () {
      var desplegable = boton.closest('details');
      boton.closest('form').reset();
      desplegable.open = false;
      desplegable.querySelector('summary').focus();
    });
  });

  function abrirDesplegableDeLaDireccion() {
    if (!location.hash) return;
    var destino = document.getElementById(decodeURIComponent(location.hash.slice(1)));
    var desplegable = destino && destino.closest('details');
    if (desplegable) {
      desplegable.open = true;
      destino.scrollIntoView();
    }
  }
  abrirDesplegableDeLaDireccion();
  window.addEventListener('hashchange', abrirDesplegableDeLaDireccion);

  function radiosDelBien(raiz, nombre) {
    return Array.prototype.filter.call(raiz.querySelectorAll('input[type="radio"]'), function (r) {
      return r.name === nombre || r.name.endsWith('.' + nombre);
    });
  }

  function prepararBien(bloque) {
    if (bloque.dataset.listo === '1') return;
    bloque.dataset.listo = '1';
    bloque.querySelectorAll('[data-muestra-si]').forEach(function (condicional) {
      var partes = condicional.dataset.muestraSi.split('=');
      var radios = radiosDelBien(bloque, partes[0]);
      function actualizar() {
        var elegido = radios.filter(function (r) { return r.checked; })[0];
        var visible = elegido && elegido.value === partes[1];
        condicional.hidden = !visible;
        condicional.querySelectorAll('select,input,textarea').forEach(function (c) { c.disabled = !visible; });
      }
      radios.forEach(function (r) { r.addEventListener('change', actualizar); });
      actualizar();
    });
    bloque.querySelectorAll('.cantidad').forEach(engancharCantidad);
    bloque.querySelectorAll('input[type="date"][data-desde-hoy]').forEach(limitarFecha);
    enlazarSubtipos(bloque);
    enlazarUnidades(bloque);
    enlazarTipoDeBien(bloque);
    var quitar = bloque.querySelector('[data-quitar-bien]');
    if (quitar) {
      quitar.addEventListener('click', function () {
        var lista = document.getElementById('lista-bienes');
        if (!lista || lista.querySelectorAll('[data-bien]').length < 2) return;
        bloque.remove();
        reindexarBienes();
      });
    }
  }

  // ---- unidad según el tipo: alimentos en kilos, bebidas en litros, el resto en unidades ----
  // Cada chip de tipo trae en data-unidades las que admite (ver Categorias); el resto
  // de las opciones se apaga. Si admite una sola, el selector se oculta (igual se envía)
  // y la unidad se escribe junto a la cantidad: "Cantidad (en kilos)". Solo "Otro" deja elegir.
  var UNIDAD_EN_TEXTO = { kg: 'en kilos', litros: 'en litros', unidades: 'en unidades' };

  // Entrega 7: en kilos y litros la cantidad lleva hasta 2 decimales (4,5 kg); en unidades,
  // solo enteros. El navegador avisa antes de enviar si no respeta el paso.
  var CON_DECIMALES = { kg: true, litros: true };
  // Entrega 7: todas las cantidades del formulario (corregir una donación tiene una por bien).
  function ajustarCantidad(raiz, unidad) {
    var decimales = !!CON_DECIMALES[unidad];
    raiz.querySelectorAll('input[data-cantidad]').forEach(function (campo) {
      campo.step = decimales ? '0.01' : '1';
      campo.min = decimales ? '0.01' : '1';
      campo.setAttribute('inputmode', decimales ? 'decimal' : 'numeric');
    });
  }

  function enlazarSubtipos(raiz) {
    var bloque = raiz.querySelector('[data-selector-subtipos]');
    if (!bloque) return;
    var select = bloque.querySelector('[data-subtipo]');
    var opcionesBloque = bloque.querySelector('[data-subtipo-opciones]');
    var otro = bloque.querySelector('[data-subtipo-otro]');
    var texto = bloque.querySelector('[data-subtipo-texto]');
    var chips = Array.prototype.slice.call(raiz.querySelectorAll('input[type="radio"][data-subtipos]'));
    var tipoAnterior = null;
    function mostrarOtro() {
      var visible = !select.disabled && select.value === 'Otro';
      otro.hidden = !visible;
      texto.disabled = !visible;
    }
    function actualizar() {
      var elegido = chips.filter(function (r) { return r.checked; })[0];
      var tipo = elegido ? elegido.value : null;
      var conservar = tipoAnterior === null || tipoAnterior === tipo;
      var valor = conservar ? select.value : '';
      if (!conservar) texto.value = '';
      select.replaceChildren();
      var vacia = document.createElement('option');
      vacia.value = ''; vacia.textContent = 'Elegí una subcategoría';
      select.appendChild(vacia);
      var opciones = elegido ? elegido.dataset.subtipos.split('|').filter(Boolean) : [];
      opciones.forEach(function (nombre) {
        var opcion = document.createElement('option');
        opcion.value = nombre; opcion.textContent = nombre;
        select.appendChild(opcion);
      });
      select.value = opciones.indexOf(valor) !== -1 ? valor : '';
      if (opciones.length === 1 && opciones[0] === 'Otro') select.value = 'Otro';
      bloque.hidden = !elegido;
      // En "Otro" solo hay lista si alguien ya agregó alguna; si no, se escribe directamente.
      opcionesBloque.hidden = tipo === 'Otro' && opciones.length <= 1;
      select.disabled = !elegido;
      tipoAnterior = tipo;
      mostrarOtro();
    }
    chips.forEach(function (r) { r.addEventListener('change', actualizar); });
    select.addEventListener('change', mostrarOtro);
    actualizar();
  }

  function enlazarUnidades(raiz) {
    var select = raiz.querySelector('select[data-unidad]');
    if (!select) return;
    var chips = Array.prototype.slice.call(raiz.querySelectorAll('input[type="radio"][data-unidades]'));
    var eleccion = select.closest('[data-elegir-unidad]');
    var textos = raiz.querySelectorAll('[data-unidad-texto]');
    function actualizar() {
      var elegido = chips.filter(function (r) { return r.checked; })[0];
      var permitidas = elegido ? elegido.dataset.unidades.split(',') : null;
      Array.prototype.forEach.call(select.options, function (op) {
        var vale = !permitidas || permitidas.indexOf(op.value) !== -1;
        op.disabled = !vale;
        op.hidden = !vale;
      });
      var actual = select.options[select.selectedIndex];
      if (!actual || actual.disabled) {
        var primera = Array.prototype.filter.call(select.options, function (op) { return !op.disabled; })[0];
        if (primera) select.value = primera.value;
      }
      var fija = permitidas && permitidas.length === 1 ? permitidas[0] : null;
      if (eleccion) eleccion.hidden = !permitidas || !!fija;
      textos.forEach(function (texto) {
        texto.textContent = fija && UNIDAD_EN_TEXTO[fija] ? '(' + UNIDAD_EN_TEXTO[fija] + ')' : '';
      });
      ajustarCantidad(raiz, select.value);
    }
    chips.forEach(function (r) { r.addEventListener('change', actualizar); });
    select.addEventListener('change', function () { ajustarCantidad(raiz, select.value); });
    actualizar();
  }

  // ---- campos según el tipo de bien: fecha, nuevo/usado o ninguno ----
  // Cada chip trae en data-tipo-bien qué dato pide su categoría (PERECIBLE, CON_ESTADO o
  // GENERICO). Un bloque con data-segun-tipo se muestra solo si coincide, y mientras está
  // oculto sus campos quedan desactivados: no se envían ni se exigen. Sin tipo elegido no
  // se muestra ninguno.
  function enlazarTipoDeBien(raiz) {
    var chips = Array.prototype.slice.call(raiz.querySelectorAll('input[type="radio"][data-tipo-bien]'));
    var bloques = raiz.querySelectorAll('[data-segun-tipo]');
    if (!chips.length || !bloques.length) return;
    function actualizar() {
      var elegido = chips.filter(function (r) { return r.checked; })[0];
      var tipo = elegido ? elegido.dataset.tipoBien : null;
      bloques.forEach(function (bloque) {
        var visible = !!tipo && bloque.dataset.segunTipo.split(',').indexOf(tipo) !== -1;
        bloque.hidden = !visible;
        bloque.querySelectorAll('select,input,textarea').forEach(function (c) { c.disabled = !visible; });
      });
    }
    chips.forEach(function (r) { r.addEventListener('change', actualizar); });
    actualizar();
  }

  document.querySelectorAll('form').forEach(function (form) {
    if (form.querySelector('[data-bien]')) return;
    enlazarSubtipos(form);
    enlazarUnidades(form);
    enlazarTipoDeBien(form);
  });

  function reindexarBienes() {
    var bloques = document.querySelectorAll('#lista-bienes [data-bien]');
    bloques.forEach(function (bloque, i) {
      var titulo = bloque.querySelector('[data-numero]');
      if (titulo) titulo.textContent = 'Bien ' + (i + 1);
      bloque.setAttribute('aria-label', 'Bien ' + (i + 1));
      bloque.querySelectorAll('[name]').forEach(function (campo) {
        var punto = campo.name.lastIndexOf('.');
        var cola = punto === -1 ? campo.name : campo.name.slice(punto + 1);
        campo.name = 'bienes[' + i + '].' + cola;
      });
      bloque.querySelectorAll('[id]').forEach(function (el) {
        if (/-\d+(?=-otro$|$)/.test(el.id)) el.id = el.id.replace(/-\d+(?=-otro$|$)/, '-' + i);
      });
      bloque.querySelectorAll('label[for]').forEach(function (el) {
        if (/-\d+(?=-otro$|$)/.test(el.htmlFor)) el.htmlFor = el.htmlFor.replace(/-\d+(?=-otro$|$)/, '-' + i);
      });
      bloque.querySelectorAll('[aria-describedby]').forEach(function (el) {
        var ref = el.getAttribute('aria-describedby');
        if (ref && /-\d+(?=-otro$|$)/.test(ref)) el.setAttribute('aria-describedby', ref.replace(/-\d+(?=-otro$|$)/, '-' + i));
      });
      var quitar = bloque.querySelector('[data-quitar-bien]');
      if (quitar) quitar.hidden = bloques.length < 2;
    });
  }

  function vaciarBien(bloque) {
    bloque.querySelectorAll('input, textarea, select').forEach(function (campo) {
      if (campo.type === 'radio' || campo.type === 'checkbox') campo.checked = false;
      else if (campo.tagName === 'SELECT') campo.selectedIndex = 0;
      else campo.value = campo.type === 'number' ? '1' : '';
      campo.setCustomValidity('');
    });
    // Sin tipo elegido no se muestra ni la fecha ni nuevo/usado (prepararBien lo acomoda).
  }

  var agregarBien = document.getElementById('agregar-bien');
  if (agregarBien) {
    agregarBien.addEventListener('click', function () {
      var lista = document.getElementById('lista-bienes');
      var origen = lista && lista.querySelector('[data-bien]');
      if (!origen) return;
      var copia = origen.cloneNode(true);
      copia.removeAttribute('data-listo');
      vaciarBien(copia);
      lista.appendChild(copia);
      reindexarBienes();
      prepararBien(copia);
      var titulo = copia.querySelector('[data-numero]');
      if (titulo) titulo.focus();
    });
    document.querySelectorAll('#lista-bienes [data-bien]').forEach(prepararBien);
    reindexarBienes();
  }

  // ---- cantidad con − / + ----------------------------------------------------------
  // Los botones mueven de a 1 aunque el campo admita decimales (4,5 kg → 5,5 kg), sin
  // bajar del mínimo; se redondea a 2 decimales para no arrastrar errores de punto flotante.
  // Si el campo va de a 1 (unidades) y quedó un decimal de antes (2,5), va al entero
  // siguiente o al anterior (3 o 2).
  function engancharCantidad(grupo) {
    var campo = grupo.querySelector('input');
    grupo.querySelectorAll('button[data-paso]').forEach(function (b) {
      b.addEventListener('click', function () {
        var min = parseFloat(campo.min || '1');
        var paso = parseInt(b.dataset.paso, 10);
        var actual = parseFloat(String(campo.value || '').replace(',', '.'));
        if (isNaN(actual)) actual = min;
        var nuevo;
        if ((parseFloat(campo.step) || 1) >= 1) {
          nuevo = paso > 0 ? Math.floor(actual) + paso : Math.ceil(actual) + paso;
        } else {
          nuevo = Math.round((actual + paso) * 100) / 100;
        }
        campo.value = String(Math.max(min, nuevo));
      });
    });
  }
  document.querySelectorAll('.cantidad').forEach(function (grupo) {
    if (grupo.closest('[data-bien]')) return;
    engancharCantidad(grupo);
  });

  // ---- contraseña: mostrar / ocultar ------------------------------------------------
  document.querySelectorAll('[data-mostrar-clave]').forEach(function (b) {
    var campo = document.getElementById(b.dataset.mostrarClave);
    if (!campo) return;
    b.addEventListener('click', function () {
      var visible = campo.type === 'text';
      campo.type = visible ? 'password' : 'text';
      b.textContent = visible ? 'Mostrar' : 'Ocultar';
      b.setAttribute('aria-pressed', visible ? 'false' : 'true');
    });
  });

  // ---- filtros: elegir una opción ya filtra (el botón queda para las fechas) -------------
  document.querySelectorAll('form[data-autoenviar]').forEach(function (form) {
    form.addEventListener('change', function (ev) {
      var t = ev.target;
      if (t && (t.type === 'radio' || t.type === 'checkbox' || t.tagName === 'SELECT')) {
        if (form.requestSubmit) { form.requestSubmit(); } else { form.submit(); }
      }
    });
  });

  // ---- fechas de vencimiento: no se puede donar algo vencido ----------------------------
  // El mínimo es hoy, en la fecha de quien usa el navegador (no la del servidor).
  function limitarFecha(campo) {
    var hoy = new Date();
    hoy.setMinutes(hoy.getMinutes() - hoy.getTimezoneOffset());
    campo.min = hoy.toISOString().slice(0, 10);
    function revisar() {
      campo.setCustomValidity(campo.value && campo.value < campo.min
        ? 'Ese bien ya está vencido: no se puede donar. Elegí una fecha de hoy en adelante.' : '');
    }
    campo.addEventListener('input', revisar);
    campo.addEventListener('change', revisar);
    revisar();
  }
  document.querySelectorAll('input[type="date"][data-desde-hoy]').forEach(function (campo) {
    if (campo.closest('[data-bien]')) return;
    limitarFecha(campo);
  });

  // ---- crear cuenta: las dos contraseñas tienen que coincidir ---------------------------
  document.querySelectorAll('form[data-repetir]').forEach(function (form) {
    var a = form.querySelector('[name="password"]');
    var b = form.querySelector('[name="repetir"]');
    if (!a || !b) return;
    function revisar() {
      b.setCustomValidity(b.value && a.value !== b.value ? 'Las contraseñas no coinciden.' : '');
    }
    a.addEventListener('input', revisar);
    b.addEventListener('input', revisar);
  });

  // ---- campanita: consulta pequeña, independiente de los datos de la pantalla ----
  var navConCampanita = document.querySelector('.nav-icono');
  var consultandoCampanita = false;
  var actualizarCampanitaPendiente = false;
  var fuente = null;

  function conectarNotificaciones() {
    if (!navConCampanita) return;
    actualizarCampanita();
    if (!window.EventSource || fuente) return;
    fuente = new EventSource('/notificaciones/eventos');
    fuente.addEventListener('actualizacion', function () {
      actualizarCampanita();
      window.dispatchEvent(new CustomEvent('donatrack:notificacion'));
    });
  }

  async function actualizarCampanita() {
    if (!navConCampanita) return;
    if (consultandoCampanita) {
      actualizarCampanitaPendiente = true;
      return;
    }
    consultandoCampanita = true;
    try {
      var respuesta = await fetch('/notificaciones/no-leidas', { cache: 'no-store' });
      if (!respuesta.ok) return;
      var datos = await respuesta.json();
      if (!Number.isFinite(datos.cantidad) || datos.cantidad < 0) return;
      var actual = navConCampanita.querySelector('.badge-no-leidas');
      if (datos.cantidad === 0) {
        if (actual) actual.remove();
        return;
      }
      if (!actual) {
        actual = document.createElement('span');
        actual.className = 'badge-no-leidas';
        navConCampanita.appendChild(actual);
      }
      actual.textContent = datos.cantidad > 99 ? '99+' : String(datos.cantidad);
      actual.setAttribute('aria-label', datos.cantidad + ' sin leer');
    } catch (e) {
      // Una falla conserva el último contador, sin bloquear la navegación.
    } finally {
      consultandoCampanita = false;
      if (actualizarCampanitaPendiente) {
        actualizarCampanitaPendiente = false;
        actualizarCampanita();
      }
    }
  }

  conectarNotificaciones();
  window.addEventListener('pagehide', function () {
    if (fuente) { fuente.close(); fuente = null; }
  });
  window.addEventListener('pageshow', function (evento) {
    if (evento.persisted) conectarNotificaciones();
  });

  // ---- emails de donantes: desplegable y búsqueda exacta en el mismo campo ----
  var selectorDonantes = document.querySelector('[data-selector-donantes]');
  if (selectorDonantes) {
    var emailDonante = selectorDonantes.querySelector('[data-donante-email]');
    var idDonante = selectorDonantes.querySelector('[data-donante-id]');
    var emailsDonantes = selectorDonantes.querySelector('datalist');
    var anteriorDonantes = selectorDonantes.querySelector('[data-donantes-anterior]');
    var siguienteDonantes = selectorDonantes.querySelector('[data-donantes-siguiente]');
    var paginaDonantes = selectorDonantes.querySelector('[data-donantes-pagina]');
    var avisoDonantes = selectorDonantes.querySelector('[data-aviso-donantes]');
    var paginaActualDonantes = 1;
    var totalPaginasDonantes = Number(selectorDonantes.dataset.totalPaginas || 1);
    var emailsConocidos = new Map();
    var consultaEmail = 0;
    var demoraEmail;
    var buscandoEmail = null;
    var cargandoDonantes = false;
    function emailNormalizado(valor) { return valor.trim().toLowerCase(); }
    Array.prototype.forEach.call(emailsDonantes.options, function (opcion) {
      emailsConocidos.set(emailNormalizado(opcion.value), opcion.dataset.id);
    });
    function elegirEmailConocido() {
      idDonante.value = emailsConocidos.get(emailNormalizado(emailDonante.value)) || '';
      return !!idDonante.value;
    }
    function agregarEmails(donantes, reemplazar) {
      if (reemplazar) emailsDonantes.replaceChildren();
      donantes.forEach(function (d) {
        if (!d.email || d.estado === 'BLOQUEADO') return;
        var email = emailNormalizado(d.email);
        emailsConocidos.set(email, String(d.id));
        if (Array.prototype.some.call(emailsDonantes.options, function (o) { return emailNormalizado(o.value) === email; })) return;
        var opcion = document.createElement('option');
        opcion.value = d.email; opcion.dataset.id = d.id;
        emailsDonantes.appendChild(opcion);
      });
    }
    async function buscarEmail() {
      if (elegirEmailConocido()) return true;
      if (!emailDonante.value || !emailDonante.validity.valid) return false;
      var email = emailNormalizado(emailDonante.value);
      var numero = ++consultaEmail;
      if (buscandoEmail) buscandoEmail.abort();
      buscandoEmail = new AbortController();
      avisoDonantes.textContent = 'Buscando email.';
      try {
        var respuesta = await fetch('/admin/donaciones/donantes?email=' + encodeURIComponent(email),
          { cache: 'no-store', signal: buscandoEmail.signal });
        if (!respuesta.ok) throw new Error('No disponible');
        var datos = await respuesta.json();
        if (!Array.isArray(datos.contenido)) throw new Error('Respuesta inválida');
        if (numero !== consultaEmail || emailNormalizado(emailDonante.value) !== email) return false;
        var persona = datos.contenido.find(function (d) { return emailNormalizado(d.email || '') === email; });
        if (!persona || persona.estado === 'BLOQUEADO') {
          var mensaje = persona ? 'No se pueden registrar donaciones para esta cuenta bloqueada.' : 'No encontramos una persona donante con ese email.';
          emailDonante.setCustomValidity(mensaje);
          avisoDonantes.textContent = mensaje;
          return false;
        }
        agregarEmails([persona], false);
        elegirEmailConocido();
        avisoDonantes.textContent = 'Email de donante seleccionado.';
        return true;
      } catch (e) {
        if (numero === consultaEmail && e.name !== 'AbortError') avisoDonantes.textContent = 'No pudimos buscar ese email. Volvé a intentarlo.';
        return false;
      }
    }
    function actualizarEmail() {
      ++consultaEmail;
      clearTimeout(demoraEmail);
      if (buscandoEmail) buscandoEmail.abort();
      idDonante.value = '';
      emailDonante.setCustomValidity('');
      avisoDonantes.textContent = '';
      if (elegirEmailConocido()) return;
      if (emailDonante.value && emailDonante.validity.valid) demoraEmail = setTimeout(buscarEmail, 300);
    }
    emailDonante.addEventListener('input', actualizarEmail);
    emailDonante.addEventListener('change', actualizarEmail);
    // Se valida la selección antes de que el indicador global deshabilite Guardar.
    selectorDonantes.closest('form').addEventListener('submit', async function (evento) {
      if (elegirEmailConocido()) return;
      evento.preventDefault();
      evento.stopImmediatePropagation();
      clearTimeout(demoraEmail);
      var formulario = evento.currentTarget;
      var boton = evento.submitter;
      if (await buscarEmail()) formulario.requestSubmit(boton || undefined);
      else emailDonante.reportValidity();
    }, true);
    async function cargarDonantes(destino) {
      if (cargandoDonantes || destino < 1 || destino > totalPaginasDonantes) return;
      cargandoDonantes = true;
      if (anteriorDonantes) anteriorDonantes.disabled = true;
      if (siguienteDonantes) siguienteDonantes.disabled = true;
      avisoDonantes.textContent = 'Cargando emails.';
      try {
        var respuesta = await fetch('/admin/donaciones/donantes?page=' + destino, { cache: 'no-store' });
        if (!respuesta.ok) throw new Error('No disponible');
        var datos = await respuesta.json();
        if (!Array.isArray(datos.contenido) || !Number.isInteger(datos.pagina)) throw new Error('Respuesta inválida');
        agregarEmails(datos.contenido, true);
        paginaActualDonantes = datos.pagina;
        totalPaginasDonantes = datos.totalPaginas;
        if (paginaDonantes) paginaDonantes.textContent = 'Página ' + datos.pagina + ' de ' + datos.totalPaginas;
        avisoDonantes.textContent = '';
      } catch (e) {
        avisoDonantes.textContent = 'No pudimos cargar los emails. Volvé a intentarlo.';
      } finally {
        cargandoDonantes = false;
        if (anteriorDonantes) anteriorDonantes.disabled = paginaActualDonantes <= 1;
        if (siguienteDonantes) siguienteDonantes.disabled = paginaActualDonantes >= totalPaginasDonantes;
      }
    }
    if (anteriorDonantes) anteriorDonantes.addEventListener('click', function () { cargarDonantes(paginaActualDonantes - 1); });
    if (siguienteDonantes) siguienteDonantes.addEventListener('click', function () { cargarDonantes(paginaActualDonantes + 1); });
    // También resuelve el email recuperado al volver de un error de validación.
    setTimeout(actualizarEmail, 0);
  }

  // ---- formularios con data-recordar: si falta o está mal un dato, no se pierde lo cargado ----
  // Al enviar se guarda lo escrito (nunca contraseñas, archivos ni campos ocultos). Si la
  // página siguiente trae un toast de error y el mismo formulario, se vuelve a completar y
  // se lleva el foco al dato que falta; así solo hay que cargar ese. Sin error, se borra.
  var PREFIJO_FORM = 'donatrack.formulario.';
  function claveDelFormulario(form) { return PREFIJO_FORM + (form.getAttribute('action') || window.location.pathname); }
  function camposRecordables(form) {
    return Array.prototype.filter.call(form.elements, function (c) {
      return c.name && c.name !== '_csrf' && ['password', 'file', 'hidden', 'submit', 'button', 'reset'].indexOf(c.type) === -1;
    });
  }
  var formulariosQueRecuerdan = document.querySelectorAll('form[data-recordar]');
  formulariosQueRecuerdan.forEach(function (form) {
    form.addEventListener('submit', function () {
      var valores = camposRecordables(form).map(function (c) {
        var marcable = c.type === 'radio' || c.type === 'checkbox';
        return { n: c.name, v: c.value, m: marcable ? c.checked : null };
      });
      try { sessionStorage.setItem(claveDelFormulario(form), JSON.stringify(valores)); } catch (e) { /* sin storage */ }
    });
  });
  try {
    if (!document.querySelector('.toast-error')) {
      Object.keys(sessionStorage).forEach(function (k) { if (k.indexOf(PREFIJO_FORM) === 0) sessionStorage.removeItem(k); });
    } else {
      formulariosQueRecuerdan.forEach(function (form) {
        var guardado = sessionStorage.getItem(claveDelFormulario(form));
        if (!guardado) return;
        sessionStorage.removeItem(claveDelFormulario(form));
        var valores = JSON.parse(guardado);
        var campos = camposRecordables(form);
        // Preparar primero las opciones dependientes para poder recuperar el subtipo guardado.
        if (form.querySelector('[data-subtipos]')) {
          campos.filter(function (c) { return c.type === 'radio'; }).forEach(function (c) {
            c.checked = valores.some(function (v) { return v.n === c.name && v.v === c.value && v.m; });
          });
          campos.filter(function (c) { return c.type === 'radio' && c.checked; }).forEach(function (c) {
            c.dispatchEvent(new Event('change', { bubbles: false }));
          });
        }
        campos.forEach(function (c) {
          var marcable = c.type === 'radio' || c.type === 'checkbox';
          var propios = valores.filter(function (v) { return v.n === c.name; });
          if (marcable) {
            c.checked = propios.some(function (v) { return v.v === c.value && v.m; });
          } else if (propios.length) {
            c.value = propios[0].v;
          }
        });
        // que se acomoden los campos que dependen de otros (Otro, recurrente, unidades)
        campos.forEach(function (c) {
          if ((c.type === 'radio' || c.type === 'checkbox') && c.checked) c.dispatchEvent(new Event('change', { bubbles: false }));
        });
        var falta = Array.prototype.filter.call(form.elements, function (c) {
          return !c.disabled && c.willValidate && !c.checkValidity();
        })[0];
        if (falta) { falta.focus(); if (form.reportValidity) form.reportValidity(); }
      });
    }
  } catch (e) { /* sin storage o datos viejos: el formulario queda vacío como antes */ }
})();
