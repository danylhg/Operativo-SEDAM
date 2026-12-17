--
-- PostgreSQL database dump
--

\restrict GJHRTgr7u2bRYNdK2QAMkiTbgz2DFkg5iHCNW6BnuAgGkfOrTRmE8XrEIg8PREE

-- Dumped from database version 18.6
-- Dumped by pg_dump version 18.6

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET transaction_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

--
-- Name: estado_area_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.estado_area_enum AS ENUM (
    'ACTIVA',
    'INACTIVA',
    'ELIMINADA'
);


--
-- Name: estado_asig_equipo_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.estado_asig_equipo_enum AS ENUM (
    'ASIGNADO',
    'DEVUELTO',
    'DA?ADO',
    'PERDIDO'
);


--
-- Name: estado_asig_equipo_operacion_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.estado_asig_equipo_operacion_enum AS ENUM (
    'ASIGNADO',
    'EN_USO',
    'LIBERADO',
    'PERDIDO',
    'DA?ADO'
);


--
-- Name: estado_asig_vehiculo_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.estado_asig_vehiculo_enum AS ENUM (
    'ASIGNADO',
    'EN_USO',
    'LIBERADO'
);


--
-- Name: estado_asignacion_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.estado_asignacion_enum AS ENUM (
    'ASIGNADO',
    'CONFIRMADO',
    'EN_CURSO',
    'LIBERADO'
);


--
-- Name: estado_aviso_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.estado_aviso_enum AS ENUM (
    'ENVIADO',
    'RECIBIDO',
    'ATENDIDO'
);


--
-- Name: estado_dispositivo_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.estado_dispositivo_enum AS ENUM (
    'DISPONIBLE',
    'ASIGNADO',
    'MANTENIMIENTO',
    'BAJA'
);


--
-- Name: estado_edificio_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.estado_edificio_enum AS ENUM (
    'ACTIVO',
    'INACTIVO',
    'ELIMINADO'
);


--
-- Name: estado_equipo_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.estado_equipo_enum AS ENUM (
    'DISPONIBLE',
    'ASIGNADO',
    'MANTENIMIENTO',
    'BAJA'
);


--
-- Name: estado_instalacion_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.estado_instalacion_enum AS ENUM (
    'INSTALADO',
    'RETIRADO',
    'DA?ADO'
);


--
-- Name: estado_operacion_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.estado_operacion_enum AS ENUM (
    'PLANIFICADA',
    'ACTIVA',
    'CERRADA',
    'CANCELADA'
);


--
-- Name: estado_ruta_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.estado_ruta_enum AS ENUM (
    'PLANIFICADA',
    'ACTIVA',
    'COMPLETADA',
    'CANCELADA'
);


--
-- Name: estado_vehiculo_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.estado_vehiculo_enum AS ENUM (
    'DISPONIBLE',
    'ASIGNADO',
    'MANTENIMIENTO',
    'BAJA'
);


--
-- Name: prioridad_operacion_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.prioridad_operacion_enum AS ENUM (
    'BAJA',
    'MEDIA',
    'ALTA'
);


--
-- Name: rol_personal_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.rol_personal_enum AS ENUM (
    'CUT',
    'CET',
    'CELL',
    'ADMIN'
);


--
-- Name: rol_usuario_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.rol_usuario_enum AS ENUM (
    'ADMIN'
);


--
-- Name: tipo_aviso_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.tipo_aviso_enum AS ENUM (
    'NOVEDAD',
    'CONTACTO',
    'EMERGENCIA',
    'INFORMATIVO'
);


--
-- Name: tipo_mensaje_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.tipo_mensaje_enum AS ENUM (
    'NORMAL',
    'SISTEMA',
    'URGENTE'
);


--
-- Name: tipo_novedad_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.tipo_novedad_enum AS ENUM (
    'SITUACION',
    'DECISION',
    'ORDEN',
    'CAMBIO_PLAN',
    'INCIDENTE',
    'OTRO'
);


--
-- Name: tipo_participante_enum; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.tipo_participante_enum AS ENUM (
    'USUARIO',
    'PERSONAL'
);


--
-- Name: fn_agregar_participante_chat_operacion(integer, integer, integer); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_agregar_participante_chat_operacion(p_id_operacion integer, p_id_usuario integer DEFAULT NULL::integer, p_id_personal integer DEFAULT NULL::integer) RETURNS integer
    LANGUAGE plpgsql
    AS $$
DECLARE
  v_id_chat INT;
  v_id_participante INT;
BEGIN
  v_id_chat := fn_get_or_create_chat_operacion(p_id_operacion);

  IF p_id_usuario IS NOT NULL THEN
    SELECT id_participante
      INTO v_id_participante
    FROM participante_chat
    WHERE id_chat = v_id_chat
      AND id_usuario = p_id_usuario
    LIMIT 1;

    IF v_id_participante IS NOT NULL THEN
      RETURN v_id_participante;
    END IF;

    INSERT INTO participante_chat (id_chat, tipo, id_usuario, id_personal)
    VALUES (v_id_chat, 'USUARIO', p_id_usuario, NULL)
    ON CONFLICT (id_chat, id_usuario) DO UPDATE
      SET id_usuario = EXCLUDED.id_usuario
    RETURNING id_participante INTO v_id_participante;

  ELSIF p_id_personal IS NOT NULL THEN
    SELECT id_participante
      INTO v_id_participante
    FROM participante_chat
    WHERE id_chat = v_id_chat
      AND id_personal = p_id_personal
    LIMIT 1;

    IF v_id_participante IS NOT NULL THEN
      RETURN v_id_participante;
    END IF;

    INSERT INTO participante_chat (id_chat, tipo, id_usuario, id_personal)
    VALUES (v_id_chat, 'PERSONAL', NULL, p_id_personal)
    ON CONFLICT (id_chat, id_personal) DO UPDATE
      SET id_personal = EXCLUDED.id_personal
    RETURNING id_participante INTO v_id_participante;

  ELSE
    RAISE EXCEPTION 'Debe enviarse id_usuario o id_personal';
  END IF;

  RETURN v_id_participante;
END;
$$;


--
-- Name: fn_get_or_create_chat_operacion(integer); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_get_or_create_chat_operacion(p_id_operacion integer) RETURNS integer
    LANGUAGE plpgsql
    AS $$
DECLARE
  v_id_chat INT;
BEGIN
  INSERT INTO chat_operacion (id_operacion, activo, fecha_cierre)
  VALUES (p_id_operacion, FALSE, NULL)
  ON CONFLICT (id_operacion) DO UPDATE
    SET id_operacion = EXCLUDED.id_operacion
  RETURNING id_chat INTO v_id_chat;

  RETURN v_id_chat;
END;
$$;


--
-- Name: fn_operacion_esta_cerrada_o_cancelada(integer); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_operacion_esta_cerrada_o_cancelada(p_id_operacion integer) RETURNS boolean
    LANGUAGE plpgsql
    AS $$
DECLARE
  v_estado estado_operacion_enum;
BEGIN
  SELECT estado INTO v_estado
  FROM operacion
  WHERE id_operacion = p_id_operacion;

  IF v_estado IS NULL THEN
    RAISE EXCEPTION 'Operaci?n % no existe', p_id_operacion;
  END IF;

  RETURN v_estado IN ('CERRADA', 'CANCELADA');
END;
$$;


--
-- Name: fn_rangos_conflictivos(timestamp with time zone, timestamp with time zone, timestamp with time zone, timestamp with time zone, interval); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_rangos_conflictivos(p_ini1 timestamp with time zone, p_fin1 timestamp with time zone, p_ini2 timestamp with time zone, p_fin2 timestamp with time zone, p_buffer interval DEFAULT '00:00:00'::interval) RETURNS boolean
    LANGUAGE plpgsql
    AS $$
BEGIN
  IF p_ini1 IS NULL OR p_ini2 IS NULL THEN
    RETURN FALSE;
  END IF;

  RETURN (p_ini1 - p_buffer) <= (COALESCE(p_fin2, 'infinity'::timestamptz) + p_buffer)
     AND (p_ini2 - p_buffer) <= (COALESCE(p_fin1, 'infinity'::timestamptz) + p_buffer);
END;
$$;


--
-- Name: fn_recalcular_estado_equipo(integer); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_recalcular_estado_equipo(p_id_equipo integer) RETURNS void
    LANGUAGE plpgsql
    AS $$
DECLARE
  v_estado estado_equipo_enum;
BEGIN
  IF EXISTS (
    SELECT 1
    FROM operacion_equipo oe
    JOIN operacion o ON o.id_operacion = oe.id_operacion
    WHERE oe.id_equipo = p_id_equipo
      AND oe.estado_asignacion IN ('ASIGNADO','EN_USO')
      AND o.estado NOT IN ('CERRADA','CANCELADA')
  )
  OR EXISTS (
    SELECT 1
    FROM personal_equipo pe
    WHERE pe.id_equipo = p_id_equipo
      AND pe.estado = 'ASIGNADO'
  ) THEN
    v_estado := 'ASIGNADO';
  ELSE
    v_estado := 'DISPONIBLE';
  END IF;

  UPDATE equipo
  SET estado = v_estado
  WHERE id_equipo = p_id_equipo
    AND estado NOT IN ('MANTENIMIENTO','BAJA');
END;
$$;


--
-- Name: fn_recalcular_estado_vehiculo(integer); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_recalcular_estado_vehiculo(p_id_vehiculo integer) RETURNS void
    LANGUAGE plpgsql
    AS $$
DECLARE
  v_estado estado_vehiculo_enum;
BEGIN
  IF EXISTS (
    SELECT 1
    FROM vehiculo_operacion vo
    JOIN operacion o ON o.id_operacion = vo.id_operacion
    WHERE vo.id_vehiculo = p_id_vehiculo
      AND vo.estado_asignacion IN ('ASIGNADO','EN_USO')
      AND o.estado NOT IN ('CERRADA','CANCELADA')
  ) THEN
    v_estado := 'ASIGNADO';
  ELSE
    v_estado := 'DISPONIBLE';
  END IF;

  UPDATE vehiculo
  SET estado = v_estado
  WHERE id_vehiculo = p_id_vehiculo
    AND estado NOT IN ('MANTENIMIENTO','BAJA');
END;
$$;


--
-- Name: fn_set_estado_operacion_creacion(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_set_estado_operacion_creacion() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  v_id_operacion INT;
  v_estado estado_operacion_enum;
BEGIN
  IF TG_OP <> 'INSERT' THEN
    RETURN NEW;
  END IF;

  IF NEW.estado_operacion_creacion IS NOT NULL THEN
    RETURN NEW;
  END IF;

  IF TG_TABLE_NAME IN (
    'asignacion_operacion_personal',
    'vehiculo_operacion',
    'operacion_equipo',
    'uso_equipo_operacion',
    'grupo_operacion',
    'grupo_equipo',
    'grupo_vehiculo',
    'mando_operacion',
    'chat_operacion',
    'puntos_interes',
    'dibujo_libre_operacion',
    'area_interes',
    'ruta_operacion',
    'marca_edificio',
    'ruta_navegacion',
    'zona_operacion',
    'tracking_personal',
    'tracking_vehiculo',
    'aviso_operacion',
    'novedad_operacion',
    'operacion_evento'
  ) THEN
    v_id_operacion := NEW.id_operacion;
  ELSIF TG_TABLE_NAME = 'grupo_personal' THEN
    SELECT go.id_operacion
      INTO v_id_operacion
    FROM grupo_operacion go
    WHERE go.id_grupo_operacion = NEW.id_grupo_operacion
    LIMIT 1;
  ELSIF TG_TABLE_NAME = 'mensaje_chat' THEN
    SELECT co.id_operacion
      INTO v_id_operacion
    FROM chat_operacion co
    WHERE co.id_chat = NEW.id_chat
    LIMIT 1;
  END IF;

  IF v_id_operacion IS NULL THEN
    RETURN NEW;
  END IF;

  SELECT estado
    INTO v_estado
  FROM operacion
  WHERE id_operacion = v_id_operacion
  LIMIT 1;

  NEW.estado_operacion_creacion := v_estado;
  RETURN NEW;
END;
$$;


--
-- Name: fn_set_estado_operacion_creacion_dispositivo(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_set_estado_operacion_creacion_dispositivo() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  v_estado estado_operacion_enum;
BEGIN
  IF TG_OP <> 'INSERT' OR NEW.estado_operacion_creacion IS NOT NULL THEN
    RETURN NEW;
  END IF;

  SELECT estado
    INTO v_estado
  FROM operacion
  WHERE id_operacion = NEW.id_operacion
  LIMIT 1;

  NEW.estado_operacion_creacion := v_estado;
  RETURN NEW;
END;
$$;


--
-- Name: fn_set_estado_operacion_creacion_media(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_set_estado_operacion_creacion_media() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  v_estado estado_operacion_enum;
BEGIN
  IF TG_OP <> 'INSERT' THEN
    RETURN NEW;
  END IF;

  IF NEW.estado_operacion_creacion IS NOT NULL THEN
    RETURN NEW;
  END IF;

  SELECT estado
    INTO v_estado
  FROM operacion
  WHERE id_operacion = NEW.id_operacion
  LIMIT 1;

  NEW.estado_operacion_creacion := v_estado;
  RETURN NEW;
END;
$$;


--
-- Name: fn_set_estado_operacion_creacion_signos_vitales(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_set_estado_operacion_creacion_signos_vitales() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  v_estado estado_operacion_enum;
BEGIN
  IF TG_OP <> 'INSERT' OR NEW.estado_operacion_creacion IS NOT NULL THEN
    RETURN NEW;
  END IF;

  SELECT estado INTO v_estado
  FROM operacion
  WHERE id_operacion = NEW.id_operacion
  LIMIT 1;

  NEW.estado_operacion_creacion := v_estado;
  RETURN NEW;
END;
$$;


--
-- Name: fn_set_estado_operacion_creacion_tracking_ext(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_set_estado_operacion_creacion_tracking_ext() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
    DECLARE
      v_estado estado_operacion_enum;
    BEGIN
      IF TG_OP <> 'INSERT' OR NEW.estado_operacion_creacion IS NOT NULL THEN
        RETURN NEW;
      END IF;

      SELECT estado
        INTO v_estado
      FROM operacion
      WHERE id_operacion = NEW.id_operacion
      LIMIT 1;

      NEW.estado_operacion_creacion := v_estado;
      RETURN NEW;
    END;
    $$;


--
-- Name: fn_sync_chat_operacion(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_sync_chat_operacion() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  v_id_chat INT;
  v_id_participante INT;
BEGIN
  v_id_chat := fn_get_or_create_chat_operacion(NEW.id_operacion);

  IF TG_OP = 'INSERT' THEN
    UPDATE chat_operacion
    SET activo = (NEW.estado = 'ACTIVA'),
        fecha_cierre = CASE
          WHEN NEW.estado IN ('CERRADA','CANCELADA') THEN NOW()
          ELSE NULL
        END
    WHERE id_chat = v_id_chat;

    PERFORM fn_agregar_participante_chat_operacion(NEW.id_operacion, NEW.creada_por, NULL);
    RETURN NEW;
  END IF;

  IF NEW.estado = 'ACTIVA' AND OLD.estado IS DISTINCT FROM NEW.estado THEN
    UPDATE chat_operacion
    SET activo = TRUE,
        fecha_cierre = NULL
    WHERE id_chat = v_id_chat;

    PERFORM fn_agregar_participante_chat_operacion(NEW.id_operacion, NEW.creada_por, NULL);

  ELSIF NEW.estado IN ('CERRADA','CANCELADA') AND OLD.estado IS DISTINCT FROM NEW.estado THEN
    UPDATE chat_operacion
    SET activo = FALSE,
        fecha_cierre = NOW()
    WHERE id_chat = v_id_chat;

    PERFORM fn_agregar_participante_chat_operacion(NEW.id_operacion, NEW.creada_por, NULL);
  END IF;

  RETURN NEW;
END;
$$;


--
-- Name: fn_sync_estado_equipo_trigger(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_sync_estado_equipo_trigger() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    PERFORM fn_recalcular_estado_equipo(OLD.id_equipo);
    RETURN OLD;
  ELSE
    PERFORM fn_recalcular_estado_equipo(NEW.id_equipo);

    IF TG_OP = 'UPDATE' AND NEW.id_equipo <> OLD.id_equipo THEN
      PERFORM fn_recalcular_estado_equipo(OLD.id_equipo);
    END IF;

    RETURN NEW;
  END IF;
END;
$$;


--
-- Name: fn_sync_estado_vehiculo_trigger(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_sync_estado_vehiculo_trigger() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    PERFORM fn_recalcular_estado_vehiculo(OLD.id_vehiculo);
    RETURN OLD;
  ELSE
    PERFORM fn_recalcular_estado_vehiculo(NEW.id_vehiculo);

    IF TG_OP = 'UPDATE' AND NEW.id_vehiculo <> OLD.id_vehiculo THEN
      PERFORM fn_recalcular_estado_vehiculo(OLD.id_vehiculo);
    END IF;

    RETURN NEW;
  END IF;
END;
$$;


--
-- Name: fn_sync_participante_chat_por_asignacion(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_sync_participante_chat_por_asignacion() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
  IF TG_OP IN ('INSERT','UPDATE') THEN
    IF NEW.estado_asignacion <> 'LIBERADO' THEN
      PERFORM fn_agregar_participante_chat_operacion(NEW.id_operacion, NULL, NEW.id_personal);
    END IF;
    RETURN NEW;
  END IF;

  RETURN OLD;
END;
$$;


--
-- Name: fn_touch_fecha_actualizacion(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_touch_fecha_actualizacion() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
  NEW.fecha_actualizacion := NOW();
  RETURN NEW;
END;
$$;


--
-- Name: fn_validar_cut_operacion(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_validar_cut_operacion() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  rol_cut rol_personal_enum;
BEGIN
  IF NEW.id_cut IS NULL THEN
    RETURN NEW;
  END IF;

  SELECT p.rol
  INTO rol_cut
  FROM personal p
  WHERE p.id_personal = NEW.id_cut;

  IF rol_cut IS NULL THEN
    RAISE EXCEPTION 'id_cut % no existe en personal', NEW.id_cut;
  END IF;

  IF rol_cut <> 'CUT' THEN
    RAISE EXCEPTION 'El responsable principal de la operaci?n debe tener rol CUT. id_cut=% tiene rol=%', NEW.id_cut, rol_cut;
  END IF;

  RETURN NEW;
END;
$$;


--
-- Name: fn_validar_destino_uso_equipo_operacion(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_validar_destino_uso_equipo_operacion() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  v_op_grupo INT;
  v_grupo_padre INT;
BEGIN
  IF NEW.fecha_devolucion IS NOT NULL THEN
    RETURN NEW;
  END IF;

  IF NOT EXISTS (
    SELECT 1
    FROM asignacion_operacion_personal
    WHERE id_operacion = NEW.id_operacion
      AND id_personal = NEW.id_personal
      AND estado_asignacion <> 'LIBERADO'
  ) THEN
    RAISE EXCEPTION
      'uso_equipo_operacion: id_personal=% no esta asignado activo a la operacion %',
      NEW.id_personal, NEW.id_operacion;
  END IF;

  IF NEW.id_vehiculo_contexto IS NOT NULL THEN
    IF NOT EXISTS (
      SELECT 1
      FROM vehiculo_operacion
      WHERE id_operacion = NEW.id_operacion
        AND id_vehiculo = NEW.id_vehiculo_contexto
        AND estado_asignacion <> 'LIBERADO'
    ) THEN
      RAISE EXCEPTION
        'uso_equipo_operacion: id_vehiculo_contexto=% no esta asignado activo a la operacion %',
        NEW.id_vehiculo_contexto, NEW.id_operacion;
    END IF;
  END IF;

  IF NEW.id_grupo_operacion IS NULL THEN
    RETURN NEW;
  END IF;

  SELECT id_operacion, id_grupo_padre
    INTO v_op_grupo, v_grupo_padre
  FROM grupo_operacion
  WHERE id_grupo_operacion = NEW.id_grupo_operacion;

  IF v_op_grupo IS NULL THEN
    RAISE EXCEPTION
      'uso_equipo_operacion: id_grupo_operacion=% no existe', NEW.id_grupo_operacion;
  END IF;

  IF v_op_grupo <> NEW.id_operacion THEN
    RAISE EXCEPTION
      'uso_equipo_operacion: id_grupo_operacion=% pertenece a la operacion %, no a %',
      NEW.id_grupo_operacion, v_op_grupo, NEW.id_operacion;
  END IF;

  IF v_grupo_padre IS NULL THEN
    RAISE EXCEPTION
      'uso_equipo_operacion: id_grupo_operacion=% es una flotilla. Solo los subgrupos pueden recibir equipos.',
      NEW.id_grupo_operacion;
  END IF;

  IF NOT EXISTS (
    SELECT 1
    FROM grupo_personal
    WHERE id_grupo_operacion = NEW.id_grupo_operacion
      AND id_personal = NEW.id_personal
  ) THEN
    RAISE EXCEPTION
      'uso_equipo_operacion: id_personal=% no pertenece al grupo %',
      NEW.id_personal, NEW.id_grupo_operacion;
  END IF;

  RETURN NEW;
END;
$$;


--
-- Name: fn_validar_destino_vehiculo_operacion(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_validar_destino_vehiculo_operacion() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  v_op_grupo INT;
  v_grupo_padre INT;
BEGIN
  IF NEW.estado_asignacion = 'LIBERADO' THEN
    RETURN NEW;
  END IF;

  IF NOT EXISTS (
    SELECT 1
    FROM asignacion_operacion_personal
    WHERE id_operacion = NEW.id_operacion
      AND id_personal = NEW.id_personal
      AND estado_asignacion <> 'LIBERADO'
  ) THEN
    RAISE EXCEPTION
      'vehiculo_operacion: id_personal=% no esta asignado activo a la operacion %',
      NEW.id_personal, NEW.id_operacion;
  END IF;

  IF NEW.id_grupo_operacion IS NULL THEN
    RETURN NEW;
  END IF;

  SELECT id_operacion, id_grupo_padre
    INTO v_op_grupo, v_grupo_padre
  FROM grupo_operacion
  WHERE id_grupo_operacion = NEW.id_grupo_operacion;

  IF v_op_grupo IS NULL THEN
    RAISE EXCEPTION
      'vehiculo_operacion: id_grupo_operacion=% no existe', NEW.id_grupo_operacion;
  END IF;

  IF v_op_grupo <> NEW.id_operacion THEN
    RAISE EXCEPTION
      'vehiculo_operacion: id_grupo_operacion=% pertenece a la operacion %, no a %',
      NEW.id_grupo_operacion, v_op_grupo, NEW.id_operacion;
  END IF;

  IF v_grupo_padre IS NULL THEN
    RAISE EXCEPTION
      'vehiculo_operacion: id_grupo_operacion=% es una flotilla. Solo los subgrupos pueden recibir vehiculos.',
      NEW.id_grupo_operacion;
  END IF;

  IF NOT EXISTS (
    SELECT 1
    FROM grupo_personal
    WHERE id_grupo_operacion = NEW.id_grupo_operacion
      AND id_personal = NEW.id_personal
  ) THEN
    RAISE EXCEPTION
      'vehiculo_operacion: id_personal=% no pertenece al grupo %',
      NEW.id_personal, NEW.id_grupo_operacion;
  END IF;

  RETURN NEW;
END;
$$;


--
-- Name: fn_validar_disponibilidad_equipo(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_validar_disponibilidad_equipo() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  v_ini TIMESTAMPTZ;
  v_fin TIMESTAMPTZ;
  r RECORD;
BEGIN
  SELECT fecha_inicio, fecha_fin INTO v_ini, v_fin
  FROM operacion WHERE id_operacion = NEW.id_operacion;

  FOR r IN
    SELECT o.codigo, o.nombre, o.fecha_inicio, o.fecha_fin
    FROM operacion_equipo oe
    JOIN operacion o ON o.id_operacion = oe.id_operacion
    WHERE oe.id_equipo = NEW.id_equipo
      AND oe.id_operacion <> NEW.id_operacion
      AND o.estado NOT IN ('CERRADA','CANCELADA')
      AND oe.estado_asignacion <> 'LIBERADO'
  LOOP
    IF fn_rangos_conflictivos(v_ini,v_fin,r.fecha_inicio,r.fecha_fin) THEN
      RAISE EXCEPTION 'Conflicto equipo %', NEW.id_equipo;
    END IF;
  END LOOP;

  RETURN NEW;
END;
$$;


--
-- Name: fn_validar_disponibilidad_personal(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_validar_disponibilidad_personal() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  v_ini TIMESTAMPTZ;
  v_fin TIMESTAMPTZ;
  r RECORD;
BEGIN
  SELECT fecha_inicio, fecha_fin INTO v_ini, v_fin
  FROM operacion WHERE id_operacion = NEW.id_operacion;

  FOR r IN
    SELECT o.codigo, o.nombre, o.fecha_inicio, o.fecha_fin
    FROM asignacion_operacion_personal a
    JOIN operacion o ON o.id_operacion = a.id_operacion
    WHERE a.id_personal = NEW.id_personal
      AND a.id_operacion <> NEW.id_operacion
      AND o.estado NOT IN ('CERRADA','CANCELADA')
      AND a.estado_asignacion <> 'LIBERADO'
  LOOP
    IF fn_rangos_conflictivos(v_ini,v_fin,r.fecha_inicio,r.fecha_fin,INTERVAL '12 hours') THEN
      RAISE EXCEPTION 'Conflicto de fechas personal %', NEW.id_personal;
    END IF;
  END LOOP;

  RETURN NEW;
END;
$$;


--
-- Name: fn_validar_disponibilidad_vehiculo(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_validar_disponibilidad_vehiculo() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  v_ini TIMESTAMPTZ;
  v_fin TIMESTAMPTZ;
  r RECORD;
BEGIN
  SELECT fecha_inicio, fecha_fin INTO v_ini, v_fin
  FROM operacion WHERE id_operacion = NEW.id_operacion;

  FOR r IN
    SELECT o.codigo, o.nombre, o.fecha_inicio, o.fecha_fin
    FROM vehiculo_operacion vo
    JOIN operacion o ON o.id_operacion = vo.id_operacion
    WHERE vo.id_vehiculo = NEW.id_vehiculo
      AND vo.id_operacion <> NEW.id_operacion
      AND o.estado NOT IN ('CERRADA','CANCELADA')
      AND vo.estado_asignacion <> 'LIBERADO'
  LOOP
    IF fn_rangos_conflictivos(v_ini,v_fin,r.fecha_inicio,r.fecha_fin) THEN
      RAISE EXCEPTION 'Conflicto veh?culo %', NEW.id_vehiculo;
    END IF;
  END LOOP;

  RETURN NEW;
END;
$$;


--
-- Name: fn_validar_geometria_area(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_validar_geometria_area() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  v_type TEXT;
  v_points INT;
BEGIN
  v_type := COALESCE(NEW.geometria->>'type','');

  IF v_type NOT IN ('Polygon','MultiPolygon') THEN
    RAISE EXCEPTION 'area_interes.geometria debe ser Polygon o MultiPolygon';
  END IF;

  IF jsonb_typeof(NEW.geometria->'coordinates') <> 'array' THEN
    RAISE EXCEPTION 'coordinates debe ser array';
  END IF;

  IF v_type = 'Polygon' THEN
    v_points := COALESCE(jsonb_array_length((NEW.geometria->'coordinates')->0),0);
    IF v_points < 4 THEN
      RAISE EXCEPTION 'Polygon necesita m?nimo 4 puntos';
    END IF;
  END IF;

  RETURN NEW;
END;
$$;


--
-- Name: fn_validar_geometria_ruta(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_validar_geometria_ruta() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  v_type TEXT;
  v_points INT;
BEGIN
  v_type := COALESCE(NEW.geometria->>'type','');

  IF v_type NOT IN ('LineString','MultiLineString') THEN
    RAISE EXCEPTION 'ruta_operacion.geometria inv?lida';
  END IF;

  IF jsonb_typeof(NEW.geometria->'coordinates') <> 'array' THEN
    RAISE EXCEPTION 'coordinates debe ser array';
  END IF;

  IF v_type = 'LineString' THEN
    v_points := COALESCE(jsonb_array_length(NEW.geometria->'coordinates'),0);
    IF v_points < 2 THEN
      RAISE EXCEPTION 'LineString necesita m?nimo 2 puntos';
    END IF;
  END IF;

  RETURN NEW;
END;
$$;


--
-- Name: fn_validar_grupo_operacion_consistente(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_validar_grupo_operacion_consistente() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  op_grupo INT;
BEGIN
  SELECT id_operacion INTO op_grupo
  FROM grupo_operacion
  WHERE id_grupo_operacion = NEW.id_grupo_operacion;

  IF op_grupo IS NULL THEN
    RAISE EXCEPTION 'No existe grupo_operacion id=%', NEW.id_grupo_operacion;
  END IF;

  IF NEW.id_operacion <> op_grupo THEN
    RAISE EXCEPTION 'id_operacion (%) no coincide con la operaci?n del grupo (%)', NEW.id_operacion, op_grupo;
  END IF;

  RETURN NEW;
END;
$$;


--
-- Name: fn_validar_mando_operacion(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_validar_mando_operacion() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  rol_cet  rol_personal_enum;
  rol_cell rol_personal_enum;
BEGIN
  SELECT p.rol INTO rol_cet
  FROM personal p
  WHERE p.id_personal = NEW.id_cet;

  SELECT p.rol INTO rol_cell
  FROM personal p
  WHERE p.id_personal = NEW.id_cell;

  IF rol_cet IS NULL THEN
    RAISE EXCEPTION 'id_cet % no existe en personal', NEW.id_cet;
  END IF;

  IF rol_cell IS NULL THEN
    RAISE EXCEPTION 'id_cell % no existe en personal', NEW.id_cell;
  END IF;

  IF rol_cet <> 'CET' THEN
    RAISE EXCEPTION 'El mando debe ser CET. id_cet=% tiene rol=%', NEW.id_cet, rol_cet;
  END IF;

  IF rol_cell <> 'CELL' THEN
    RAISE EXCEPTION 'El subordinado debe ser CELL. id_cell=% tiene rol=%', NEW.id_cell, rol_cell;
  END IF;

  RETURN NEW;
END;
$$;


--
-- Name: fn_validar_media_stream_modificable(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_validar_media_stream_modificable() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  v_id_operacion INT;
  v_estado estado_operacion_enum;
BEGIN
  v_id_operacion := COALESCE(NEW.id_operacion, OLD.id_operacion);

  SELECT estado
    INTO v_estado
  FROM operacion
  WHERE id_operacion = v_id_operacion;

  IF v_estado IN ('CERRADA','CANCELADA') THEN
    IF TG_OP = 'UPDATE' AND NEW.status IN ('STOPPED','ERROR') THEN
      RETURN NEW;
    END IF;

    RAISE EXCEPTION
      'La operacion % esta en estado %, no se permiten modificaciones en media_stream_session',
      v_id_operacion, v_estado;
  END IF;

  RETURN COALESCE(NEW, OLD);
END;
$$;


--
-- Name: fn_validar_operacion_modificable(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_validar_operacion_modificable() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  v_id_operacion INT;
  v_estado estado_operacion_enum;
BEGIN
  v_id_operacion := NULL;

  IF TG_TABLE_NAME IN (
    'asignacion_operacion_personal',
    'vehiculo_operacion',
    'uso_equipo_operacion',
    'operacion_equipo',
    'grupo_operacion',
    'grupo_equipo',
    'grupo_vehiculo',
    'mando_operacion',
    'puntos_interes',
    'dibujo_libre_operacion',
    'area_interes',
    'ruta_operacion',
    'ruta_navegacion',
    'marca_edificio',
    'zona_operacion',
    'chat_operacion',
    'aviso_operacion',
    'novedad_operacion',
    'tracking_personal',
    'tracking_vehiculo'
  ) THEN
    v_id_operacion := COALESCE(NEW.id_operacion, OLD.id_operacion);
  END IF;

  IF TG_TABLE_NAME = 'grupo_personal' THEN
    SELECT go.id_operacion
    INTO v_id_operacion
    FROM grupo_operacion go
    WHERE go.id_grupo_operacion = COALESCE(NEW.id_grupo_operacion, OLD.id_grupo_operacion)
    LIMIT 1;
  END IF;

  IF TG_TABLE_NAME = 'participante_chat' THEN
    SELECT co.id_operacion
    INTO v_id_operacion
    FROM chat_operacion co
    WHERE co.id_chat = COALESCE(NEW.id_chat, OLD.id_chat)
    LIMIT 1;
  END IF;

  IF TG_TABLE_NAME = 'mensaje_chat' THEN
    SELECT co.id_operacion
    INTO v_id_operacion
    FROM chat_operacion co
    WHERE co.id_chat = COALESCE(NEW.id_chat, OLD.id_chat)
    LIMIT 1;
  END IF;

  IF v_id_operacion IS NULL THEN
    RAISE EXCEPTION
      'No se pudo resolver id_operacion para la tabla % en fn_validar_operacion_modificable()',
      TG_TABLE_NAME;
  END IF;

  SELECT o.estado INTO v_estado
  FROM operacion o
  WHERE o.id_operacion = v_id_operacion;

  IF v_estado IN ('CERRADA','CANCELADA') THEN
    IF TG_TABLE_NAME = 'chat_operacion' THEN
      IF TG_OP IN ('INSERT','UPDATE') AND NEW.activo = FALSE THEN
        RETURN NEW;
      END IF;
    END IF;

    IF TG_TABLE_NAME = 'mensaje_chat' THEN
      IF TG_OP <> 'DELETE' AND NEW.tipo_mensaje = 'SISTEMA' THEN
        RETURN NEW;
      END IF;
    END IF;

    IF TG_TABLE_NAME = 'participante_chat' THEN
      IF TG_OP = 'UPDATE'
         AND NEW.id_chat = OLD.id_chat
         AND NEW.tipo = OLD.tipo
         AND NEW.id_usuario IS NOT DISTINCT FROM OLD.id_usuario
         AND NEW.id_personal IS NOT DISTINCT FROM OLD.id_personal THEN
        RETURN NEW;
      END IF;
    END IF;

    IF TG_TABLE_NAME = 'asignacion_operacion_personal' THEN
      IF TG_OP = 'UPDATE' AND NEW.estado_asignacion = 'LIBERADO' THEN
        RETURN NEW;
      END IF;
    END IF;

    IF TG_TABLE_NAME = 'vehiculo_operacion' THEN
      IF TG_OP = 'UPDATE' AND NEW.estado_asignacion = 'LIBERADO' THEN
        RETURN NEW;
      END IF;
    END IF;

    IF TG_TABLE_NAME = 'operacion_equipo' THEN
      IF TG_OP = 'UPDATE' AND NEW.estado_asignacion = 'LIBERADO' THEN
        RETURN NEW;
      END IF;
    END IF;

    RAISE EXCEPTION
      'La operacion % esta en estado %, no se permiten modificaciones en %',
      v_id_operacion, v_estado, TG_TABLE_NAME;
  END IF;

  RETURN COALESCE(NEW, OLD);
END;
$$;


--
-- Name: fn_validar_signos_vitales_operacion_modificable(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_validar_signos_vitales_operacion_modificable() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  v_estado estado_operacion_enum;
BEGIN
  SELECT estado INTO v_estado
  FROM operacion
  WHERE id_operacion = COALESCE(NEW.id_operacion, OLD.id_operacion)
  LIMIT 1;

  IF v_estado IN ('CERRADA', 'CANCELADA') THEN
    RAISE EXCEPTION
      'La operacion % esta en estado %, no se permiten modificaciones en signos_vitales_personal',
      COALESCE(NEW.id_operacion, OLD.id_operacion),
      v_estado;
  END IF;

  RETURN COALESCE(NEW, OLD);
END;
$$;


--
-- Name: fn_validar_stock_equipo_grupo(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_validar_stock_equipo_grupo() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  total_operacion INT;
  total_ya_asignado_grupos INT;
BEGIN
  SELECT oe.cantidad
    INTO total_operacion
  FROM operacion_equipo oe
  WHERE oe.id_operacion = NEW.id_operacion
    AND oe.id_equipo    = NEW.id_equipo;

  IF total_operacion IS NULL THEN
    RAISE EXCEPTION
      'No existe operacion_equipo para (id_operacion=%, id_equipo=%). Primero asigna el equipo a la operaci?n.',
      NEW.id_operacion, NEW.id_equipo;
  END IF;

  SELECT COALESCE(SUM(ge.cantidad), 0)
    INTO total_ya_asignado_grupos
  FROM grupo_equipo ge
  WHERE ge.id_operacion = NEW.id_operacion
    AND ge.id_equipo    = NEW.id_equipo
    AND ge.id_grupo_operacion <> NEW.id_grupo_operacion;

  IF (total_ya_asignado_grupos + NEW.cantidad) > total_operacion THEN
    RAISE EXCEPTION
      'Exceso de stock: Operaci?n tiene %, ya repartido %, intento de a?adir % (id_operacion=%, id_equipo=%).',
      total_operacion, total_ya_asignado_grupos, NEW.cantidad, NEW.id_operacion, NEW.id_equipo;
  END IF;

  RETURN NEW;
END;
$$;


--
-- Name: fn_validar_tracking_ext_modificable(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_validar_tracking_ext_modificable() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
    DECLARE
      v_id_operacion INT;
      v_estado estado_operacion_enum;
    BEGIN
      v_id_operacion := COALESCE(NEW.id_operacion, OLD.id_operacion);

      SELECT estado
        INTO v_estado
      FROM operacion
      WHERE id_operacion = v_id_operacion
      LIMIT 1;

      IF v_estado IN ('CERRADA','CANCELADA') THEN
        RAISE EXCEPTION
          'La operacion % esta en estado %, no se permiten modificaciones en %',
          v_id_operacion, v_estado, TG_TABLE_NAME;
      END IF;

      RETURN COALESCE(NEW, OLD);
    END;
    $$;


SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: area_interes; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.area_interes (
    id_area integer NOT NULL,
    id_operacion integer NOT NULL,
    tipo_creador public.tipo_participante_enum NOT NULL,
    id_usuario integer,
    id_personal integer,
    nombre text NOT NULL,
    descripcion text,
    geometria jsonb NOT NULL,
    color text DEFAULT '#FF4500'::text NOT NULL,
    estado public.estado_area_enum DEFAULT 'ACTIVA'::public.estado_area_enum NOT NULL,
    fecha_creacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_actualizacion timestamp with time zone DEFAULT now() NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT area_interes_check CHECK ((((tipo_creador = 'USUARIO'::public.tipo_participante_enum) AND (id_usuario IS NOT NULL) AND (id_personal IS NULL)) OR ((tipo_creador = 'PERSONAL'::public.tipo_participante_enum) AND (id_personal IS NOT NULL) AND (id_usuario IS NULL)))),
    CONSTRAINT chk_area_color_hex CHECK ((color ~* '^#[0-9A-F]{6}$'::text))
);


--
-- Name: area_interes_id_area_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.area_interes_id_area_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: area_interes_id_area_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.area_interes_id_area_seq OWNED BY public.area_interes.id_area;


--
-- Name: asignacion_operacion_personal; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.asignacion_operacion_personal (
    id_operacion integer NOT NULL,
    id_personal integer NOT NULL,
    rol_en_operacion text,
    estado_asignacion public.estado_asignacion_enum DEFAULT 'ASIGNADO'::public.estado_asignacion_enum NOT NULL,
    fecha_asignacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_fin_asignacion timestamp with time zone,
    asignado_por integer NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT asignacion_operacion_personal_check CHECK (((fecha_fin_asignacion IS NULL) OR (fecha_fin_asignacion >= fecha_asignacion)))
);


--
-- Name: aviso_operacion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.aviso_operacion (
    id_aviso integer NOT NULL,
    id_operacion integer NOT NULL,
    id_personal_emisor integer NOT NULL,
    tipo_receptor public.tipo_participante_enum,
    id_personal_receptor integer,
    id_usuario_receptor integer,
    tipo_aviso public.tipo_aviso_enum DEFAULT 'INFORMATIVO'::public.tipo_aviso_enum NOT NULL,
    contenido text NOT NULL,
    estado public.estado_aviso_enum DEFAULT 'ENVIADO'::public.estado_aviso_enum NOT NULL,
    fecha_envio timestamp with time zone DEFAULT now() NOT NULL,
    fecha_atencion timestamp with time zone,
    fecha_actualizacion timestamp with time zone DEFAULT now() NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT aviso_operacion_check CHECK (((fecha_atencion IS NULL) OR (fecha_atencion >= fecha_envio))),
    CONSTRAINT aviso_operacion_check1 CHECK (((tipo_receptor IS NULL) OR ((tipo_receptor = 'PERSONAL'::public.tipo_participante_enum) AND (id_personal_receptor IS NOT NULL) AND (id_usuario_receptor IS NULL)) OR ((tipo_receptor = 'USUARIO'::public.tipo_participante_enum) AND (id_usuario_receptor IS NOT NULL) AND (id_personal_receptor IS NULL))))
);


--
-- Name: aviso_operacion_id_aviso_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.aviso_operacion_id_aviso_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: aviso_operacion_id_aviso_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.aviso_operacion_id_aviso_seq OWNED BY public.aviso_operacion.id_aviso;


--
-- Name: chat_operacion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.chat_operacion (
    id_chat integer NOT NULL,
    id_operacion integer NOT NULL,
    fecha_creacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_cierre timestamp with time zone,
    activo boolean DEFAULT true NOT NULL,
    fecha_actualizacion timestamp with time zone DEFAULT now() NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT chat_operacion_check CHECK (((fecha_cierre IS NULL) OR (fecha_cierre >= fecha_creacion)))
);


--
-- Name: chat_operacion_id_chat_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.chat_operacion_id_chat_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: chat_operacion_id_chat_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.chat_operacion_id_chat_seq OWNED BY public.chat_operacion.id_chat;


--
-- Name: dibujo_libre_operacion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.dibujo_libre_operacion (
    id_dibujo integer NOT NULL,
    tipo_creador public.tipo_participante_enum NOT NULL,
    id_usuario integer,
    id_personal integer,
    id_operacion integer NOT NULL,
    puntos jsonb DEFAULT '[]'::jsonb NOT NULL,
    color text DEFAULT '#FFFFFF'::text NOT NULL,
    grosor numeric(6,2) DEFAULT 3 NOT NULL,
    activo boolean DEFAULT true NOT NULL,
    fecha_creacion timestamp with time zone DEFAULT now() NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT dibujo_libre_operacion_check CHECK ((((tipo_creador = 'USUARIO'::public.tipo_participante_enum) AND (id_usuario IS NOT NULL) AND (id_personal IS NULL)) OR ((tipo_creador = 'PERSONAL'::public.tipo_participante_enum) AND (id_personal IS NOT NULL) AND (id_usuario IS NULL))))
);


--
-- Name: dibujo_libre_operacion_id_dibujo_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.dibujo_libre_operacion_id_dibujo_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: dibujo_libre_operacion_id_dibujo_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.dibujo_libre_operacion_id_dibujo_seq OWNED BY public.dibujo_libre_operacion.id_dibujo;


--
-- Name: dispositivo; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.dispositivo (
    id_dispositivo integer NOT NULL,
    imagen_disp text,
    tipo text NOT NULL,
    marca text NOT NULL,
    modelo text NOT NULL,
    numero_telefono text,
    imei text,
    numero_serie text,
    sistema_operativo text,
    identificador_app text,
    estado public.estado_dispositivo_enum DEFAULT 'DISPONIBLE'::public.estado_dispositivo_enum NOT NULL,
    detalles text,
    fecha_creacion timestamp with time zone DEFAULT now() NOT NULL,
    sesion_trabajo text,
    CONSTRAINT dispositivo_tipo_check CHECK ((tipo = ANY (ARRAY['TELEFONO'::text, 'TABLET'::text, 'SMARTWATCH'::text, 'LORA'::text, 'LAPTOP'::text, 'RADIO'::text, 'GPS'::text, 'OTRO'::text])))
);


--
-- Name: dispositivo_id_dispositivo_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.dispositivo_id_dispositivo_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: dispositivo_id_dispositivo_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.dispositivo_id_dispositivo_seq OWNED BY public.dispositivo.id_dispositivo;


--
-- Name: equipo; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.equipo (
    id_equipo integer NOT NULL,
    numero_serie text NOT NULL,
    nombre text NOT NULL,
    categoria text NOT NULL,
    estado public.estado_equipo_enum DEFAULT 'DISPONIBLE'::public.estado_equipo_enum NOT NULL,
    fecha_creacion timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: equipo_comunicacion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.equipo_comunicacion (
    id_equipo integer NOT NULL,
    imagen_eqcom text,
    marca text,
    modelo text,
    notas text
);


--
-- Name: equipo_id_equipo_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.equipo_id_equipo_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: equipo_id_equipo_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.equipo_id_equipo_seq OWNED BY public.equipo.id_equipo;


--
-- Name: equipo_tactico; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.equipo_tactico (
    id_equipo integer NOT NULL,
    imagen_eqtac text,
    tipo_tactico text,
    calibre text,
    nivel text,
    notas text
);


--
-- Name: geo_mensaje; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.geo_mensaje (
    id_operacion integer NOT NULL,
    id_geo_msg bigint NOT NULL,
    lat double precision NOT NULL,
    lon double precision NOT NULL,
    texto text NOT NULL,
    autor text,
    id_personal_autor integer,
    id_usuario_autor integer,
    visibilidad text DEFAULT 'PRIVADO'::text NOT NULL,
    fecha_creacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_actualizacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_eliminacion timestamp with time zone
);


--
-- Name: grupo_equipo; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.grupo_equipo (
    id_grupo_operacion integer NOT NULL,
    id_operacion integer NOT NULL,
    id_equipo integer NOT NULL,
    cantidad integer DEFAULT 1 NOT NULL,
    uso_en_grupo text,
    estado_asignacion public.estado_asig_equipo_operacion_enum DEFAULT 'ASIGNADO'::public.estado_asig_equipo_operacion_enum NOT NULL,
    fecha_asignacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_fin_asignacion timestamp with time zone,
    asignado_por integer NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT grupo_equipo_cantidad_check CHECK ((cantidad > 0)),
    CONSTRAINT grupo_equipo_check CHECK (((fecha_fin_asignacion IS NULL) OR (fecha_fin_asignacion >= fecha_asignacion)))
);


--
-- Name: grupo_operacion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.grupo_operacion (
    id_grupo_operacion integer NOT NULL,
    id_operacion integer NOT NULL,
    nombre text NOT NULL,
    apodo text,
    id_grupo_padre integer,
    descripcion text,
    creado_por integer NOT NULL,
    fecha_creacion timestamp with time zone DEFAULT now() NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT chk_flotilla_nombre_requerido CHECK (((apodo IS DISTINCT FROM 'FLOTILLA'::text) OR ((nombre IS NOT NULL) AND (TRIM(BOTH FROM nombre) <> ''::text)))),
    CONSTRAINT chk_grupo_no_autopadre CHECK (((id_grupo_padre IS NULL) OR (id_grupo_padre <> id_grupo_operacion)))
);


--
-- Name: grupo_operacion_id_grupo_operacion_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.grupo_operacion_id_grupo_operacion_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: grupo_operacion_id_grupo_operacion_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.grupo_operacion_id_grupo_operacion_seq OWNED BY public.grupo_operacion.id_grupo_operacion;


--
-- Name: grupo_personal; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.grupo_personal (
    id_grupo_operacion integer NOT NULL,
    id_personal integer NOT NULL,
    rol_en_grupo text,
    fecha_asignacion timestamp with time zone DEFAULT now() NOT NULL,
    asignado_por integer NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum
);


--
-- Name: grupo_vehiculo; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.grupo_vehiculo (
    id_grupo_operacion integer NOT NULL,
    id_operacion integer NOT NULL,
    id_vehiculo integer NOT NULL,
    id_personal integer NOT NULL,
    uso_en_grupo text,
    estado_asignacion public.estado_asig_vehiculo_enum DEFAULT 'ASIGNADO'::public.estado_asig_vehiculo_enum NOT NULL,
    fecha_asignacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_fin_asignacion timestamp with time zone,
    asignado_por integer NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT grupo_vehiculo_check CHECK (((fecha_fin_asignacion IS NULL) OR (fecha_fin_asignacion >= fecha_asignacion)))
);


--
-- Name: mando_operacion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.mando_operacion (
    id_operacion integer NOT NULL,
    id_cet integer NOT NULL,
    id_cell integer NOT NULL,
    fecha_asignacion timestamp with time zone DEFAULT now() NOT NULL,
    asignado_por integer NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT chk_mando_distinto CHECK ((id_cet <> id_cell))
);


--
-- Name: marca_edificio; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.marca_edificio (
    id_marca integer NOT NULL,
    id_operacion integer NOT NULL,
    tipo_creador public.tipo_participante_enum NOT NULL,
    id_usuario integer,
    id_personal integer,
    nombre text NOT NULL,
    tipo_estructura text NOT NULL,
    latitud numeric(8,5) NOT NULL,
    longitud numeric(9,5) NOT NULL,
    estado public.estado_edificio_enum DEFAULT 'ACTIVO'::public.estado_edificio_enum NOT NULL,
    fecha_creacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_actualizacion timestamp with time zone DEFAULT now() NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT chk_marca_latitud CHECK (((latitud >= ('-90'::integer)::numeric) AND (latitud <= (90)::numeric))),
    CONSTRAINT chk_marca_longitud CHECK (((longitud >= ('-180'::integer)::numeric) AND (longitud <= (180)::numeric))),
    CONSTRAINT marca_edificio_check CHECK ((((tipo_creador = 'USUARIO'::public.tipo_participante_enum) AND (id_usuario IS NOT NULL) AND (id_personal IS NULL)) OR ((tipo_creador = 'PERSONAL'::public.tipo_participante_enum) AND (id_personal IS NOT NULL) AND (id_usuario IS NULL))))
);


--
-- Name: marca_edificio_id_marca_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.marca_edificio_id_marca_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: marca_edificio_id_marca_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.marca_edificio_id_marca_seq OWNED BY public.marca_edificio.id_marca;


--
-- Name: media_stream_recording; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.media_stream_recording (
    id_recording bigint NOT NULL,
    id_stream bigint NOT NULL,
    id_operacion integer NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum,
    mime_type text DEFAULT 'video/webm'::text NOT NULL,
    storage_path text NOT NULL,
    original_filename text,
    size_bytes bigint DEFAULT 0 NOT NULL,
    duration_ms bigint,
    recorded_by_tabla text,
    recorded_by_id integer,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    recorded_started_at timestamp with time zone,
    recorded_ended_at timestamp with time zone,
    CONSTRAINT media_stream_recording_size_bytes_check CHECK ((size_bytes >= 0))
);


--
-- Name: media_stream_recording_id_recording_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.media_stream_recording_id_recording_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: media_stream_recording_id_recording_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.media_stream_recording_id_recording_seq OWNED BY public.media_stream_recording.id_recording;


--
-- Name: media_stream_session; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.media_stream_session (
    id_stream bigint NOT NULL,
    id_operacion integer NOT NULL,
    id_usuario integer,
    id_personal integer,
    estado_operacion_creacion public.estado_operacion_enum,
    kind text NOT NULL,
    status text DEFAULT 'ACTIVE'::text NOT NULL,
    label text,
    protocol text DEFAULT 'HYBRID'::text NOT NULL,
    source_type text DEFAULT 'ANDROID'::text NOT NULL,
    stream_key text NOT NULL,
    rtmp_publish_url text,
    rtmp_playback_url text,
    playback_url text,
    external_device_id text,
    publisher_socket_id text,
    viewer_count integer DEFAULT 0 NOT NULL,
    consent_ack boolean DEFAULT false NOT NULL,
    foreground_notice boolean DEFAULT false NOT NULL,
    created_by_tabla text,
    created_by_id integer,
    started_at timestamp with time zone DEFAULT now() NOT NULL,
    last_seen_at timestamp with time zone,
    ended_at timestamp with time zone,
    id_equipo integer,
    id_dispositivo integer,
    CONSTRAINT media_stream_session_kind_check CHECK ((kind = ANY (ARRAY['AUDIO'::text, 'VIDEO'::text, 'AUDIO_VIDEO'::text]))),
    CONSTRAINT media_stream_session_status_check CHECK ((status = ANY (ARRAY['ACTIVE'::text, 'STOPPED'::text, 'ERROR'::text]))),
    CONSTRAINT media_stream_session_viewer_count_check CHECK ((viewer_count >= 0))
);


--
-- Name: media_stream_session_id_stream_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.media_stream_session_id_stream_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: media_stream_session_id_stream_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.media_stream_session_id_stream_seq OWNED BY public.media_stream_session.id_stream;


--
-- Name: mensaje_chat; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.mensaje_chat (
    id_mensaje integer NOT NULL,
    id_chat integer NOT NULL,
    id_participante integer NOT NULL,
    contenido text NOT NULL,
    tipo_mensaje public.tipo_mensaje_enum DEFAULT 'NORMAL'::public.tipo_mensaje_enum NOT NULL,
    destinatario_rol text DEFAULT 'GLOBAL'::text,
    destino_tipo text,
    destino_id text,
    destino_label text,
    attachment_kind text,
    attachment_url text,
    attachment_mime text,
    attachment_name text,
    attachment_size bigint,
    attachment_duration_ms bigint,
    fecha_envio timestamp with time zone DEFAULT now() NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum
);


--
-- Name: mensaje_chat_id_mensaje_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.mensaje_chat_id_mensaje_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: mensaje_chat_id_mensaje_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.mensaje_chat_id_mensaje_seq OWNED BY public.mensaje_chat.id_mensaje;


--
-- Name: novedad_operacion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.novedad_operacion (
    id_novedad integer NOT NULL,
    id_operacion integer NOT NULL,
    tipo_creador public.tipo_participante_enum NOT NULL,
    id_usuario integer,
    id_personal integer,
    tipo_novedad public.tipo_novedad_enum DEFAULT 'OTRO'::public.tipo_novedad_enum NOT NULL,
    titulo text NOT NULL,
    descripcion text,
    solo_mando boolean DEFAULT true NOT NULL,
    fecha_registro timestamp with time zone DEFAULT now() NOT NULL,
    fecha_actualizacion timestamp with time zone DEFAULT now() NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT novedad_operacion_check CHECK ((((tipo_creador = 'USUARIO'::public.tipo_participante_enum) AND (id_usuario IS NOT NULL) AND (id_personal IS NULL)) OR ((tipo_creador = 'PERSONAL'::public.tipo_participante_enum) AND (id_personal IS NOT NULL) AND (id_usuario IS NULL))))
);


--
-- Name: novedad_operacion_id_novedad_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.novedad_operacion_id_novedad_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: novedad_operacion_id_novedad_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.novedad_operacion_id_novedad_seq OWNED BY public.novedad_operacion.id_novedad;


--
-- Name: operacion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.operacion (
    id_operacion integer NOT NULL,
    codigo text NOT NULL,
    nombre text NOT NULL,
    descripcion text,
    prioridad public.prioridad_operacion_enum DEFAULT 'MEDIA'::public.prioridad_operacion_enum NOT NULL,
    estado public.estado_operacion_enum DEFAULT 'PLANIFICADA'::public.estado_operacion_enum NOT NULL,
    fecha_inicio timestamp with time zone,
    fecha_fin timestamp with time zone,
    fecha_creacion timestamp with time zone DEFAULT now() NOT NULL,
    creada_por integer NOT NULL,
    id_cut integer,
    fecha_actualizacion timestamp with time zone DEFAULT now() NOT NULL,
    hora_inicio character varying(5),
    CONSTRAINT operacion_check CHECK (((fecha_inicio IS NULL) OR (fecha_fin IS NULL) OR (fecha_fin >= fecha_inicio)))
);


--
-- Name: operacion_cuadricula; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.operacion_cuadricula (
    id_cuadricula bigint NOT NULL,
    id_operacion integer NOT NULL,
    size text NOT NULL,
    filas integer NOT NULL,
    columnas integer NOT NULL,
    nombres jsonb DEFAULT '[]'::jsonb NOT NULL,
    activo boolean DEFAULT true NOT NULL,
    creado_por_tipo text,
    id_usuario integer,
    id_personal integer,
    fecha_creacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_actualizacion timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: operacion_cuadricula_id_cuadricula_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.operacion_cuadricula_id_cuadricula_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: operacion_cuadricula_id_cuadricula_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.operacion_cuadricula_id_cuadricula_seq OWNED BY public.operacion_cuadricula.id_cuadricula;


--
-- Name: operacion_dispositivo; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.operacion_dispositivo (
    id_operacion integer NOT NULL,
    id_dispositivo integer NOT NULL,
    id_personal integer NOT NULL,
    estado_asignacion text DEFAULT 'ASIGNADO'::text NOT NULL,
    fecha_asignacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_devolucion timestamp with time zone,
    asignado_por integer NOT NULL,
    notas text,
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT operacion_dispositivo_check CHECK (((fecha_devolucion IS NULL) OR (fecha_devolucion >= fecha_asignacion))),
    CONSTRAINT operacion_dispositivo_estado_asignacion_check CHECK ((estado_asignacion = ANY (ARRAY['ASIGNADO'::text, 'LIBERADO'::text, 'DEVUELTO'::text, 'PERDIDO'::text, 'DANADO'::text])))
);


--
-- Name: operacion_equipo; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.operacion_equipo (
    id_operacion_equipo integer NOT NULL,
    id_operacion integer NOT NULL,
    id_equipo integer NOT NULL,
    id_personal integer,
    id_vehiculo integer,
    cantidad integer DEFAULT 1 NOT NULL,
    uso_en_operacion text,
    estado_asignacion public.estado_asig_equipo_operacion_enum DEFAULT 'ASIGNADO'::public.estado_asig_equipo_operacion_enum NOT NULL,
    fecha_asignacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_fin_asignacion timestamp with time zone,
    asignado_por integer NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT operacion_equipo_cantidad_check CHECK ((cantidad > 0)),
    CONSTRAINT operacion_equipo_check CHECK (((fecha_fin_asignacion IS NULL) OR (fecha_fin_asignacion >= fecha_asignacion)))
);


--
-- Name: operacion_equipo_id_operacion_equipo_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.operacion_equipo_id_operacion_equipo_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: operacion_equipo_id_operacion_equipo_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.operacion_equipo_id_operacion_equipo_seq OWNED BY public.operacion_equipo.id_operacion_equipo;


--
-- Name: operacion_evento; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.operacion_evento (
    id_evento bigint NOT NULL,
    id_operacion integer NOT NULL,
    tipo_evento text NOT NULL,
    entidad_tipo text NOT NULL,
    entidad_id text,
    payload jsonb DEFAULT '{}'::jsonb NOT NULL,
    actor_tipo text,
    id_usuario integer,
    id_personal integer,
    occurred_at timestamp with time zone DEFAULT now() NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum
);


--
-- Name: operacion_evento_id_evento_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.operacion_evento_id_evento_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: operacion_evento_id_evento_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.operacion_evento_id_evento_seq OWNED BY public.operacion_evento.id_evento;


--
-- Name: operacion_id_operacion_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.operacion_id_operacion_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: operacion_id_operacion_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.operacion_id_operacion_seq OWNED BY public.operacion.id_operacion;


--
-- Name: participante_chat; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.participante_chat (
    id_participante integer NOT NULL,
    id_chat integer NOT NULL,
    tipo public.tipo_participante_enum NOT NULL,
    id_usuario integer,
    id_personal integer,
    CONSTRAINT participante_chat_check CHECK ((((tipo = 'USUARIO'::public.tipo_participante_enum) AND (id_usuario IS NOT NULL) AND (id_personal IS NULL)) OR ((tipo = 'PERSONAL'::public.tipo_participante_enum) AND (id_personal IS NOT NULL) AND (id_usuario IS NULL))))
);


--
-- Name: participante_chat_id_participante_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.participante_chat_id_participante_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: participante_chat_id_participante_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.participante_chat_id_participante_seq OWNED BY public.participante_chat.id_participante;


--
-- Name: personal; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.personal (
    id_personal integer NOT NULL,
    rol public.rol_personal_enum NOT NULL,
    apodo text NOT NULL,
    nombre text NOT NULL,
    apellido text NOT NULL,
    puesto text,
    username text NOT NULL,
    password_hash text NOT NULL,
    activo boolean DEFAULT true NOT NULL,
    fecha_creacion timestamp with time zone DEFAULT now() NOT NULL,
    creado_por integer NOT NULL,
    ultimo_acceso timestamp with time zone,
    debe_cambiar_password boolean DEFAULT false NOT NULL,
    password_temporal_expira timestamp with time zone,
    password_actualizado timestamp with time zone
);


--
-- Name: personal_equipo; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.personal_equipo (
    id_personal integer NOT NULL,
    id_equipo integer NOT NULL,
    cantidad integer DEFAULT 1 NOT NULL,
    estado public.estado_asig_equipo_enum DEFAULT 'ASIGNADO'::public.estado_asig_equipo_enum NOT NULL,
    fecha_asignacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_devolucion timestamp with time zone,
    asignado_por integer NOT NULL,
    CONSTRAINT personal_equipo_cantidad_check CHECK ((cantidad > 0)),
    CONSTRAINT personal_equipo_check CHECK (((fecha_devolucion IS NULL) OR (fecha_devolucion >= fecha_asignacion)))
);


--
-- Name: personal_id_personal_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.personal_id_personal_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: personal_id_personal_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.personal_id_personal_seq OWNED BY public.personal.id_personal;


--
-- Name: ptt_asignacion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.ptt_asignacion (
    id_ptt bigint NOT NULL,
    direccion_bluetooth character varying(32) NOT NULL,
    nombre_anunciado character varying(120),
    alias character varying(24) NOT NULL,
    id_personal integer NOT NULL,
    actualizado_en timestamp with time zone DEFAULT now() NOT NULL,
    creado_en timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: ptt_asignacion_id_ptt_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.ptt_asignacion_id_ptt_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: ptt_asignacion_id_ptt_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.ptt_asignacion_id_ptt_seq OWNED BY public.ptt_asignacion.id_ptt;


--
-- Name: ptt_assignment; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.ptt_assignment (
    id_ptt_assignment bigint NOT NULL,
    owner_table character varying(20) NOT NULL,
    owner_id integer NOT NULL,
    bluetooth_address character varying(17) NOT NULL,
    advertised_name character varying(100),
    alias character varying(100) DEFAULT 'PTT'::character varying NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT ptt_assignment_owner_table_check CHECK (((owner_table)::text = ANY (ARRAY[('usuario'::character varying)::text, ('personal'::character varying)::text])))
);


--
-- Name: ptt_assignment_id_ptt_assignment_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.ptt_assignment_id_ptt_assignment_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: ptt_assignment_id_ptt_assignment_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.ptt_assignment_id_ptt_assignment_seq OWNED BY public.ptt_assignment.id_ptt_assignment;


--
-- Name: puntos_interes; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.puntos_interes (
    id_poi integer NOT NULL,
    tipo_creador public.tipo_participante_enum NOT NULL,
    id_usuario integer,
    id_personal integer,
    nombre text NOT NULL,
    tipo_poi text NOT NULL,
    latitud numeric(9,6) NOT NULL,
    longitud numeric(9,6) NOT NULL,
    descripcion text,
    color text DEFAULT '#FFD700'::text NOT NULL,
    icono_src text,
    sidc text,
    id_operacion integer,
    activo boolean DEFAULT true NOT NULL,
    fecha_creacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_actualizacion timestamp with time zone DEFAULT now() NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum,
    visibilidad character varying(10) DEFAULT 'PUBLICO'::character varying NOT NULL,
    editor_nombre character varying(255),
    velocidad_kmh numeric(8,2),
    rumbo_grados numeric(5,2),
    movimiento_desde timestamp with time zone,
    CONSTRAINT chk_poi_latitud CHECK (((latitud >= ('-90'::integer)::numeric) AND (latitud <= (90)::numeric))),
    CONSTRAINT chk_poi_longitud CHECK (((longitud >= ('-180'::integer)::numeric) AND (longitud <= (180)::numeric))),
    CONSTRAINT puntos_interes_check CHECK ((((tipo_creador = 'USUARIO'::public.tipo_participante_enum) AND (id_usuario IS NOT NULL) AND (id_personal IS NULL)) OR ((tipo_creador = 'PERSONAL'::public.tipo_participante_enum) AND (id_personal IS NOT NULL) AND (id_usuario IS NULL))))
);


--
-- Name: puntos_interes_id_poi_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.puntos_interes_id_poi_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: puntos_interes_id_poi_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.puntos_interes_id_poi_seq OWNED BY public.puntos_interes.id_poi;


--
-- Name: ruta_navegacion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.ruta_navegacion (
    id_ruta integer NOT NULL,
    id_operacion integer NOT NULL,
    geojson jsonb NOT NULL,
    origen_lat double precision NOT NULL,
    origen_lon double precision NOT NULL,
    destino_lat double precision NOT NULL,
    destino_lon double precision NOT NULL,
    distancia_m double precision,
    duracion_s double precision,
    created_by_tipo character varying(10),
    id_usuario integer,
    id_personal integer,
    id_vehiculo integer,
    activo boolean DEFAULT true NOT NULL,
    fecha_eliminacion timestamp without time zone,
    eliminado_por_tipo character varying(20),
    id_usuario_elim integer,
    id_personal_elim integer,
    fecha_creacion timestamp with time zone DEFAULT now(),
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT chk_creador_ruta_nav CHECK (((((created_by_tipo)::text = 'USUARIO'::text) AND (id_usuario IS NOT NULL) AND (id_personal IS NULL)) OR (((created_by_tipo)::text = 'PERSONAL'::text) AND (id_personal IS NOT NULL) AND (id_usuario IS NULL)))),
    CONSTRAINT ruta_navegacion_created_by_tipo_check CHECK (((created_by_tipo)::text = ANY (ARRAY[('USUARIO'::character varying)::text, ('PERSONAL'::character varying)::text])))
);


--
-- Name: ruta_navegacion_id_ruta_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.ruta_navegacion_id_ruta_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: ruta_navegacion_id_ruta_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.ruta_navegacion_id_ruta_seq OWNED BY public.ruta_navegacion.id_ruta;


--
-- Name: ruta_operacion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.ruta_operacion (
    id_ruta integer NOT NULL,
    id_operacion integer NOT NULL,
    tipo_creador public.tipo_participante_enum NOT NULL,
    id_usuario integer,
    id_personal integer,
    nombre text NOT NULL,
    descripcion text,
    geometria jsonb NOT NULL,
    color text DEFAULT '#1E90FF'::text NOT NULL,
    estado public.estado_ruta_enum DEFAULT 'PLANIFICADA'::public.estado_ruta_enum NOT NULL,
    fecha_creacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_actualizacion timestamp with time zone DEFAULT now() NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT chk_ruta_color_hex CHECK ((color ~* '^#[0-9A-F]{6}$'::text)),
    CONSTRAINT ruta_operacion_check CHECK ((((tipo_creador = 'USUARIO'::public.tipo_participante_enum) AND (id_usuario IS NOT NULL) AND (id_personal IS NULL)) OR ((tipo_creador = 'PERSONAL'::public.tipo_participante_enum) AND (id_personal IS NOT NULL) AND (id_usuario IS NULL))))
);


--
-- Name: ruta_operacion_id_ruta_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.ruta_operacion_id_ruta_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: ruta_operacion_id_ruta_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.ruta_operacion_id_ruta_seq OWNED BY public.ruta_operacion.id_ruta;


--
-- Name: signos_vitales_personal; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.signos_vitales_personal (
    id_signo_vital bigint NOT NULL,
    id_operacion integer NOT NULL,
    id_personal integer NOT NULL,
    frecuencia_cardiaca_bpm numeric(5,2),
    oxigenacion_spo2 numeric(5,2),
    temperatura_c numeric(4,2),
    frecuencia_respiratoria_rpm numeric(5,2),
    presion_sistolica_mmhg numeric(5,2),
    presion_diastolica_mmhg numeric(5,2),
    pasos bigint,
    presion_barometrica_hpa numeric(7,2),
    bateria_pct numeric(5,2),
    latitud numeric(8,5),
    longitud numeric(9,5),
    dispositivo_id text,
    origen text DEFAULT 'SMARTWATCH'::text NOT NULL,
    metadata jsonb DEFAULT '{}'::jsonb NOT NULL,
    "timestamp" timestamp with time zone DEFAULT now() NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT chk_svp_alguna_medicion CHECK (((frecuencia_cardiaca_bpm IS NOT NULL) OR (oxigenacion_spo2 IS NOT NULL) OR (temperatura_c IS NOT NULL) OR (frecuencia_respiratoria_rpm IS NOT NULL) OR (presion_sistolica_mmhg IS NOT NULL) OR (presion_diastolica_mmhg IS NOT NULL) OR (pasos IS NOT NULL) OR (presion_barometrica_hpa IS NOT NULL) OR (bateria_pct IS NOT NULL))),
    CONSTRAINT chk_svp_baro CHECK (((presion_barometrica_hpa IS NULL) OR ((presion_barometrica_hpa >= (300)::numeric) AND (presion_barometrica_hpa <= (1100)::numeric)))),
    CONSTRAINT chk_svp_bateria CHECK (((bateria_pct IS NULL) OR ((bateria_pct >= (0)::numeric) AND (bateria_pct <= (100)::numeric)))),
    CONSTRAINT chk_svp_fc CHECK (((frecuencia_cardiaca_bpm IS NULL) OR ((frecuencia_cardiaca_bpm >= (20)::numeric) AND (frecuencia_cardiaca_bpm <= (240)::numeric)))),
    CONSTRAINT chk_svp_latitud CHECK (((latitud IS NULL) OR ((latitud >= ('-90'::integer)::numeric) AND (latitud <= (90)::numeric)))),
    CONSTRAINT chk_svp_longitud CHECK (((longitud IS NULL) OR ((longitud >= ('-180'::integer)::numeric) AND (longitud <= (180)::numeric)))),
    CONSTRAINT chk_svp_pasos CHECK (((pasos IS NULL) OR (pasos >= 0))),
    CONSTRAINT chk_svp_presion CHECK ((((presion_sistolica_mmhg IS NULL) OR ((presion_sistolica_mmhg >= (30)::numeric) AND (presion_sistolica_mmhg <= (260)::numeric))) AND ((presion_diastolica_mmhg IS NULL) OR ((presion_diastolica_mmhg >= (20)::numeric) AND (presion_diastolica_mmhg <= (180)::numeric))))),
    CONSTRAINT chk_svp_resp CHECK (((frecuencia_respiratoria_rpm IS NULL) OR ((frecuencia_respiratoria_rpm >= (1)::numeric) AND (frecuencia_respiratoria_rpm <= (80)::numeric)))),
    CONSTRAINT chk_svp_spo2 CHECK (((oxigenacion_spo2 IS NULL) OR ((oxigenacion_spo2 >= (0)::numeric) AND (oxigenacion_spo2 <= (100)::numeric)))),
    CONSTRAINT chk_svp_temp CHECK (((temperatura_c IS NULL) OR ((temperatura_c >= (25)::numeric) AND (temperatura_c <= (45)::numeric))))
);


--
-- Name: signos_vitales_personal_id_signo_vital_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.signos_vitales_personal_id_signo_vital_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: signos_vitales_personal_id_signo_vital_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.signos_vitales_personal_id_signo_vital_seq OWNED BY public.signos_vitales_personal.id_signo_vital;


--
-- Name: tracking_dispositivo; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.tracking_dispositivo (
    id_tracking bigint NOT NULL,
    id_operacion integer NOT NULL,
    id_dispositivo integer NOT NULL,
    latitud numeric(8,5) NOT NULL,
    longitud numeric(9,5) NOT NULL,
    altitud numeric(7,2),
    velocidad_kmh numeric(6,2),
    rumbo_grados numeric(5,2),
    precision_m numeric(6,2),
    bateria_pct numeric(5,2),
    serial_dispositivo text,
    "timestamp" timestamp with time zone DEFAULT now() NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT chk_td_bateria CHECK (((bateria_pct IS NULL) OR ((bateria_pct >= (0)::numeric) AND (bateria_pct <= (100)::numeric)))),
    CONSTRAINT chk_td_latitud CHECK (((latitud >= ('-90'::integer)::numeric) AND (latitud <= (90)::numeric))),
    CONSTRAINT chk_td_longitud CHECK (((longitud >= ('-180'::integer)::numeric) AND (longitud <= (180)::numeric))),
    CONSTRAINT chk_td_rumbo CHECK (((rumbo_grados IS NULL) OR ((rumbo_grados >= (0)::numeric) AND (rumbo_grados <= (360)::numeric))))
);


--
-- Name: tracking_dispositivo_id_tracking_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.tracking_dispositivo_id_tracking_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: tracking_dispositivo_id_tracking_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.tracking_dispositivo_id_tracking_seq OWNED BY public.tracking_dispositivo.id_tracking;


--
-- Name: tracking_equipo; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.tracking_equipo (
    id_tracking bigint NOT NULL,
    id_operacion integer NOT NULL,
    id_equipo integer NOT NULL,
    latitud numeric(8,5) NOT NULL,
    longitud numeric(9,5) NOT NULL,
    altitud numeric(7,2),
    velocidad_kmh numeric(6,2),
    rumbo_grados numeric(5,2),
    precision_m numeric(6,2),
    bateria_pct numeric(5,2),
    conectado boolean,
    dron_encendido boolean,
    modo_vuelo text,
    pitch_grados numeric(7,2),
    roll_grados numeric(7,2),
    satelites integer,
    tiempo_vuelo_s numeric(10,2),
    serial_dispositivo text,
    "timestamp" timestamp with time zone DEFAULT now() NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT chk_te_latitud CHECK (((latitud >= ('-90'::integer)::numeric) AND (latitud <= (90)::numeric))),
    CONSTRAINT chk_te_longitud CHECK (((longitud >= ('-180'::integer)::numeric) AND (longitud <= (180)::numeric))),
    CONSTRAINT chk_te_rumbo CHECK (((rumbo_grados IS NULL) OR ((rumbo_grados >= (0)::numeric) AND (rumbo_grados <= (360)::numeric))))
);


--
-- Name: tracking_equipo_id_tracking_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.tracking_equipo_id_tracking_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: tracking_equipo_id_tracking_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.tracking_equipo_id_tracking_seq OWNED BY public.tracking_equipo.id_tracking;


--
-- Name: tracking_personal; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.tracking_personal (
    id_tracking bigint NOT NULL,
    id_operacion integer NOT NULL,
    id_personal integer NOT NULL,
    latitud numeric(8,5) NOT NULL,
    longitud numeric(9,5) NOT NULL,
    altitud numeric(7,2),
    velocidad_kmh numeric(6,2),
    rumbo_grados numeric(5,2),
    precision_m numeric(6,2),
    "timestamp" timestamp with time zone DEFAULT now() NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum,
    fuente_tracking text,
    dispositivos_fuente jsonb,
    confianza_tracking text,
    CONSTRAINT chk_tp_latitud CHECK (((latitud >= ('-90'::integer)::numeric) AND (latitud <= (90)::numeric))),
    CONSTRAINT chk_tp_longitud CHECK (((longitud >= ('-180'::integer)::numeric) AND (longitud <= (180)::numeric))),
    CONSTRAINT chk_tp_rumbo CHECK (((rumbo_grados IS NULL) OR ((rumbo_grados >= (0)::numeric) AND (rumbo_grados <= (360)::numeric))))
);


--
-- Name: tracking_personal_id_tracking_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.tracking_personal_id_tracking_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: tracking_personal_id_tracking_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.tracking_personal_id_tracking_seq OWNED BY public.tracking_personal.id_tracking;


--
-- Name: tracking_sedam; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.tracking_sedam (
    id_tracking bigint NOT NULL,
    id_unidad text NOT NULL,
    nombre text,
    proveedor text DEFAULT 'SEDAM'::text NOT NULL,
    sesion text,
    latitud double precision NOT NULL,
    longitud double precision NOT NULL,
    rumbo_grados double precision,
    velocidad double precision,
    fecha_reporte timestamp with time zone DEFAULT now() NOT NULL,
    fecha_recepcion timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT chk_ts_latitud CHECK (((latitud >= ('-90'::integer)::double precision) AND (latitud <= (90)::double precision))),
    CONSTRAINT chk_ts_longitud CHECK (((longitud >= ('-180'::integer)::double precision) AND (longitud <= (180)::double precision)))
);


--
-- Name: tracking_sedam_id_tracking_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.tracking_sedam_id_tracking_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: tracking_sedam_id_tracking_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.tracking_sedam_id_tracking_seq OWNED BY public.tracking_sedam.id_tracking;


--
-- Name: tracking_vehiculo; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.tracking_vehiculo (
    id_tracking bigint NOT NULL,
    id_operacion integer NOT NULL,
    id_vehiculo integer NOT NULL,
    latitud numeric(8,5) NOT NULL,
    longitud numeric(9,5) NOT NULL,
    altitud numeric(7,2),
    velocidad_kmh numeric(6,2),
    rumbo_grados numeric(5,2),
    precision_m numeric(6,2),
    "timestamp" timestamp with time zone DEFAULT now() NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT chk_tv_latitud CHECK (((latitud >= ('-90'::integer)::numeric) AND (latitud <= (90)::numeric))),
    CONSTRAINT chk_tv_longitud CHECK (((longitud >= ('-180'::integer)::numeric) AND (longitud <= (180)::numeric))),
    CONSTRAINT chk_tv_rumbo CHECK (((rumbo_grados IS NULL) OR ((rumbo_grados >= (0)::numeric) AND (rumbo_grados <= (360)::numeric))))
);


--
-- Name: tracking_vehiculo_id_tracking_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.tracking_vehiculo_id_tracking_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: tracking_vehiculo_id_tracking_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.tracking_vehiculo_id_tracking_seq OWNED BY public.tracking_vehiculo.id_tracking;


--
-- Name: uso_equipo_operacion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.uso_equipo_operacion (
    id_operacion integer NOT NULL,
    id_equipo integer NOT NULL,
    id_personal integer NOT NULL,
    cantidad integer DEFAULT 1 NOT NULL,
    fecha_asignacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_devolucion timestamp with time zone,
    asignado_por integer NOT NULL,
    notas text,
    id_uso_equipo_operacion integer NOT NULL,
    id_vehiculo_contexto integer,
    id_grupo_operacion integer,
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT chk_equipo_siempre_personal CHECK ((id_personal IS NOT NULL)),
    CONSTRAINT uso_equipo_operacion_cantidad_check CHECK ((cantidad > 0)),
    CONSTRAINT uso_equipo_operacion_check CHECK (((fecha_devolucion IS NULL) OR (fecha_devolucion >= fecha_asignacion)))
);


--
-- Name: uso_equipo_operacion_id_uso_equipo_operacion_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.uso_equipo_operacion_id_uso_equipo_operacion_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: uso_equipo_operacion_id_uso_equipo_operacion_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.uso_equipo_operacion_id_uso_equipo_operacion_seq OWNED BY public.uso_equipo_operacion.id_uso_equipo_operacion;


--
-- Name: usuario; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.usuario (
    id_usuario integer NOT NULL,
    rol public.rol_usuario_enum NOT NULL,
    nombre text NOT NULL,
    apellido text NOT NULL,
    puesto text,
    username text NOT NULL,
    password_hash text NOT NULL,
    activo boolean DEFAULT true NOT NULL,
    fecha_creacion timestamp with time zone DEFAULT now() NOT NULL,
    ultimo_acceso timestamp with time zone,
    debe_cambiar_password boolean DEFAULT false NOT NULL,
    password_temporal_expira timestamp with time zone,
    password_actualizado timestamp with time zone
);


--
-- Name: usuario_id_usuario_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.usuario_id_usuario_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: usuario_id_usuario_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.usuario_id_usuario_seq OWNED BY public.usuario.id_usuario;


--
-- Name: v_capas_mapa_operacion; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.v_capas_mapa_operacion AS
 SELECT puntos_interes.id_operacion,
    'POI'::text AS tipo_capa,
    puntos_interes.id_poi AS id_elemento,
    puntos_interes.nombre,
    puntos_interes.tipo_poi AS subtipo,
    puntos_interes.latitud,
    puntos_interes.longitud,
    NULL::jsonb AS geometria,
    puntos_interes.color,
    puntos_interes.icono_src,
    puntos_interes.sidc,
    (puntos_interes.activo)::text AS estado,
    puntos_interes.fecha_creacion,
    puntos_interes.estado_operacion_creacion
   FROM public.puntos_interes
  WHERE (puntos_interes.activo = true)
UNION ALL
 SELECT area_interes.id_operacion,
    'AREA'::text AS tipo_capa,
    area_interes.id_area AS id_elemento,
    area_interes.nombre,
    NULL::text AS subtipo,
    NULL::numeric AS latitud,
    NULL::numeric AS longitud,
    area_interes.geometria,
    area_interes.color,
    NULL::text AS icono_src,
    NULL::text AS sidc,
    (area_interes.estado)::text AS estado,
    area_interes.fecha_creacion,
    area_interes.estado_operacion_creacion
   FROM public.area_interes
  WHERE (area_interes.estado = 'ACTIVA'::public.estado_area_enum)
UNION ALL
 SELECT ruta_operacion.id_operacion,
    'RUTA'::text AS tipo_capa,
    ruta_operacion.id_ruta AS id_elemento,
    ruta_operacion.nombre,
    NULL::text AS subtipo,
    NULL::numeric AS latitud,
    NULL::numeric AS longitud,
    ruta_operacion.geometria,
    ruta_operacion.color,
    NULL::text AS icono_src,
    NULL::text AS sidc,
    (ruta_operacion.estado)::text AS estado,
    ruta_operacion.fecha_creacion,
    ruta_operacion.estado_operacion_creacion
   FROM public.ruta_operacion
  WHERE (ruta_operacion.estado = ANY (ARRAY['PLANIFICADA'::public.estado_ruta_enum, 'ACTIVA'::public.estado_ruta_enum]))
UNION ALL
 SELECT marca_edificio.id_operacion,
    'EDIFICIO'::text AS tipo_capa,
    marca_edificio.id_marca AS id_elemento,
    marca_edificio.nombre,
    marca_edificio.tipo_estructura AS subtipo,
    marca_edificio.latitud,
    marca_edificio.longitud,
    NULL::jsonb AS geometria,
    NULL::text AS color,
    NULL::text AS icono_src,
    NULL::text AS sidc,
    (marca_edificio.estado)::text AS estado,
    marca_edificio.fecha_creacion,
    marca_edificio.estado_operacion_creacion
   FROM public.marca_edificio
  WHERE (marca_edificio.estado = 'ACTIVO'::public.estado_edificio_enum);


--
-- Name: v_chat_feed; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.v_chat_feed AS
 SELECT co.id_chat,
    co.id_operacion,
    m.id_mensaje,
    m.fecha_envio,
    m.tipo_mensaje,
    m.contenido,
    m.destinatario_rol,
    m.destino_tipo,
    m.destino_id,
    m.destino_label,
    pc.tipo AS tipo_participante,
    pc.id_usuario,
    pc.id_personal,
        CASE
            WHEN (pc.tipo = 'USUARIO'::public.tipo_participante_enum) THEN ((u.nombre || ' '::text) || u.apellido)
            ELSE (((((p.nombre || ' '::text) || p.apellido) || ' ('::text) || (p.rol)::text) || ')'::text)
        END AS autor_nombre,
    m.estado_operacion_creacion
   FROM ((((public.chat_operacion co
     JOIN public.mensaje_chat m ON ((m.id_chat = co.id_chat)))
     JOIN public.participante_chat pc ON ((pc.id_participante = m.id_participante)))
     LEFT JOIN public.usuario u ON ((u.id_usuario = pc.id_usuario)))
     LEFT JOIN public.personal p ON ((p.id_personal = pc.id_personal)));


--
-- Name: v_chat_participantes_operacion; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.v_chat_participantes_operacion AS
 SELECT co.id_operacion,
    co.id_chat,
    pc.id_participante,
    pc.tipo,
    pc.id_usuario,
    pc.id_personal,
        CASE
            WHEN (pc.tipo = 'USUARIO'::public.tipo_participante_enum) THEN ((u.nombre || ' '::text) || u.apellido)
            ELSE (((p.apodo || ' ('::text) || (p.rol)::text) || ')'::text)
        END AS display_name,
        CASE
            WHEN (pc.tipo = 'USUARIO'::public.tipo_participante_enum) THEN u.username
            ELSE p.username
        END AS username_ref
   FROM (((public.chat_operacion co
     JOIN public.participante_chat pc ON ((pc.id_chat = co.id_chat)))
     LEFT JOIN public.usuario u ON ((u.id_usuario = pc.id_usuario)))
     LEFT JOIN public.personal p ON ((p.id_personal = pc.id_personal)));


--
-- Name: v_grupo_arbol; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.v_grupo_arbol AS
 SELECT g.id_operacion,
    g.id_grupo_operacion,
    g.id_grupo_padre,
    gp.nombre AS nombre_padre,
    gp.apodo AS apodo_padre,
    g.nombre AS nombre_grupo,
    g.apodo AS apodo_grupo,
        CASE
            WHEN (g.id_grupo_padre IS NULL) THEN 'PADRE'::text
            ELSE 'SUBGRUPO'::text
        END AS tipo_grupo,
        CASE
            WHEN (g.id_grupo_padre IS NULL) THEN COALESCE(g.apodo, g.nombre)
            ELSE g.nombre
        END AS label_ui,
    g.descripcion,
    g.fecha_creacion,
    g.creado_por
   FROM (public.grupo_operacion g
     LEFT JOIN public.grupo_operacion gp ON ((gp.id_grupo_operacion = g.id_grupo_padre)));


--
-- Name: vehiculo; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.vehiculo (
    id_vehiculo integer NOT NULL,
    imagen_veh text,
    codigo_interno text NOT NULL,
    tipo text,
    alias text,
    estado public.estado_vehiculo_enum DEFAULT 'DISPONIBLE'::public.estado_vehiculo_enum NOT NULL,
    capacidad integer,
    fecha_creacion timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: v_grupo_recursos; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.v_grupo_recursos AS
 SELECT ge.id_operacion,
    ge.id_grupo_operacion,
    'EQUIPO'::text AS tipo_recurso,
    ge.id_equipo AS id_recurso,
    e.nombre AS recurso_nombre,
    e.categoria AS recurso_categoria,
    ge.cantidad,
    (ge.estado_asignacion)::text AS estado_asignacion,
    ge.uso_en_grupo,
    ge.fecha_asignacion,
    ge.fecha_fin_asignacion,
    ge.asignado_por
   FROM (public.grupo_equipo ge
     JOIN public.equipo e ON ((e.id_equipo = ge.id_equipo)))
UNION ALL
 SELECT gv.id_operacion,
    gv.id_grupo_operacion,
    'VEHICULO'::text AS tipo_recurso,
    gv.id_vehiculo AS id_recurso,
    v.codigo_interno AS recurso_nombre,
    COALESCE(v.alias, ''::text) AS recurso_categoria,
    1 AS cantidad,
    (gv.estado_asignacion)::text AS estado_asignacion,
    gv.uso_en_grupo,
    gv.fecha_asignacion,
    gv.fecha_fin_asignacion,
    gv.asignado_por
   FROM (public.grupo_vehiculo gv
     JOIN public.vehiculo v ON ((v.id_vehiculo = gv.id_vehiculo)));


--
-- Name: v_mando_operacion_detalle; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.v_mando_operacion_detalle AS
 SELECT mo.id_operacion,
    o.id_cut,
    cut.apodo AS cut_apodo,
    cut.nombre AS cut_nombre,
    cut.apellido AS cut_apellido,
    mo.id_cet,
    cet.apodo AS cet_apodo,
    cet.nombre AS cet_nombre,
    cet.apellido AS cet_apellido,
    mo.id_cell,
    cell.apodo AS cell_apodo,
    cell.nombre AS cell_nombre,
    cell.apellido AS cell_apellido,
    mo.fecha_asignacion,
    mo.asignado_por
   FROM ((((public.mando_operacion mo
     JOIN public.operacion o ON ((o.id_operacion = mo.id_operacion)))
     LEFT JOIN public.personal cut ON ((cut.id_personal = o.id_cut)))
     JOIN public.personal cet ON ((cet.id_personal = mo.id_cet)))
     JOIN public.personal cell ON ((cell.id_personal = mo.id_cell)));


--
-- Name: vehiculo_operacion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.vehiculo_operacion (
    id_operacion integer NOT NULL,
    id_vehiculo integer NOT NULL,
    id_personal integer NOT NULL,
    nivel_asignacion character varying(50) DEFAULT 'OPERACION'::character varying,
    uso_en_operacion text,
    estado_asignacion public.estado_asig_vehiculo_enum DEFAULT 'ASIGNADO'::public.estado_asig_vehiculo_enum NOT NULL,
    fecha_asignacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_fin_asignacion timestamp with time zone,
    asignado_por integer NOT NULL,
    id_grupo_operacion integer,
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT chk_vehiculo_responsable_humano CHECK ((id_personal IS NOT NULL)),
    CONSTRAINT vehiculo_operacion_check CHECK (((fecha_fin_asignacion IS NULL) OR (fecha_fin_asignacion >= fecha_asignacion)))
);


--
-- Name: v_operacion_resumen; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.v_operacion_resumen AS
 SELECT o.id_operacion,
    o.codigo,
    o.nombre,
    o.estado,
    o.prioridad,
    o.fecha_inicio,
    o.fecha_fin,
    o.fecha_creacion,
    o.creada_por,
    o.id_cut,
    cut.apodo AS cut_apodo,
    cut.nombre AS cut_nombre,
    cut.apellido AS cut_apellido,
    ( SELECT count(*) AS count
           FROM public.asignacion_operacion_personal a
          WHERE (a.id_operacion = o.id_operacion)) AS total_personal,
    ( SELECT count(*) AS count
           FROM (public.asignacion_operacion_personal a
             JOIN public.personal p ON ((p.id_personal = a.id_personal)))
          WHERE ((a.id_operacion = o.id_operacion) AND (p.rol = 'CET'::public.rol_personal_enum))) AS total_cet,
    ( SELECT count(*) AS count
           FROM (public.asignacion_operacion_personal a
             JOIN public.personal p ON ((p.id_personal = a.id_personal)))
          WHERE ((a.id_operacion = o.id_operacion) AND (p.rol = 'CELL'::public.rol_personal_enum))) AS total_cell,
    ( SELECT count(*) AS count
           FROM public.vehiculo_operacion vo
          WHERE (vo.id_operacion = o.id_operacion)) AS total_vehiculos,
    ( SELECT COALESCE(sum(oe.cantidad), (0)::bigint) AS "coalesce"
           FROM public.operacion_equipo oe
          WHERE (oe.id_operacion = o.id_operacion)) AS total_equipos_reservados,
    ( SELECT count(*) AS count
           FROM public.grupo_operacion g
          WHERE (g.id_operacion = o.id_operacion)) AS total_grupos
   FROM (public.operacion o
     LEFT JOIN public.personal cut ON ((cut.id_personal = o.id_cut)));


--
-- Name: v_operacion_resumen_extendido; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.v_operacion_resumen_extendido AS
 SELECT id_operacion,
    codigo,
    nombre,
    estado,
    prioridad,
    fecha_inicio,
    fecha_fin,
    fecha_creacion,
    fecha_actualizacion,
    creada_por,
    ( SELECT count(*) AS count
           FROM public.asignacion_operacion_personal a
          WHERE ((a.id_operacion = o.id_operacion) AND (a.estado_asignacion <> 'LIBERADO'::public.estado_asignacion_enum))) AS total_personal_activo,
    ( SELECT count(*) AS count
           FROM (public.asignacion_operacion_personal a
             JOIN public.personal p ON ((p.id_personal = a.id_personal)))
          WHERE ((a.id_operacion = o.id_operacion) AND (p.rol = 'CET'::public.rol_personal_enum) AND (a.estado_asignacion <> 'LIBERADO'::public.estado_asignacion_enum))) AS total_cet,
    ( SELECT count(*) AS count
           FROM (public.asignacion_operacion_personal a
             JOIN public.personal p ON ((p.id_personal = a.id_personal)))
          WHERE ((a.id_operacion = o.id_operacion) AND (p.rol = 'CELL'::public.rol_personal_enum) AND (a.estado_asignacion <> 'LIBERADO'::public.estado_asignacion_enum))) AS total_cell,
    ( SELECT count(*) AS count
           FROM public.grupo_operacion g
          WHERE (g.id_operacion = o.id_operacion)) AS total_grupos,
    ( SELECT count(*) AS count
           FROM public.vehiculo_operacion vo
          WHERE ((vo.id_operacion = o.id_operacion) AND (vo.estado_asignacion <> 'LIBERADO'::public.estado_asig_vehiculo_enum))) AS total_vehiculos,
    ( SELECT COALESCE(sum(oe.cantidad), (0)::bigint) AS "coalesce"
           FROM public.operacion_equipo oe
          WHERE ((oe.id_operacion = o.id_operacion) AND (oe.estado_asignacion <> 'LIBERADO'::public.estado_asig_equipo_operacion_enum))) AS total_equipos_reservados,
    ( SELECT count(*) AS count
           FROM public.puntos_interes poi
          WHERE ((poi.id_operacion = o.id_operacion) AND (poi.activo = true))) AS total_poi,
    ( SELECT count(*) AS count
           FROM public.area_interes ai
          WHERE ((ai.id_operacion = o.id_operacion) AND (ai.estado = 'ACTIVA'::public.estado_area_enum))) AS total_areas,
    ( SELECT count(*) AS count
           FROM public.ruta_operacion ro
          WHERE ((ro.id_operacion = o.id_operacion) AND (ro.estado = ANY (ARRAY['PLANIFICADA'::public.estado_ruta_enum, 'ACTIVA'::public.estado_ruta_enum])))) AS total_rutas,
    ( SELECT count(*) AS count
           FROM public.marca_edificio me
          WHERE ((me.id_operacion = o.id_operacion) AND (me.estado = 'ACTIVO'::public.estado_edificio_enum))) AS total_estructuras,
    ( SELECT co.activo
           FROM public.chat_operacion co
          WHERE (co.id_operacion = o.id_operacion)
         LIMIT 1) AS chat_activo
   FROM public.operacion o;


--
-- Name: v_poi_detalle; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.v_poi_detalle AS
 SELECT poi.id_poi,
    poi.tipo_creador,
    poi.id_usuario,
        CASE
            WHEN (poi.id_usuario IS NOT NULL) THEN ((u.nombre || ' '::text) || u.apellido)
            ELSE NULL::text
        END AS usuario_nombre,
    poi.id_personal,
        CASE
            WHEN (poi.id_personal IS NOT NULL) THEN (((p.apodo || ' ('::text) || (p.rol)::text) || ')'::text)
            ELSE NULL::text
        END AS personal_nombre,
    poi.nombre,
    poi.tipo_poi,
    poi.latitud,
    poi.longitud,
    poi.descripcion,
    poi.icono_src,
    poi.sidc,
    poi.id_operacion,
    poi.activo,
    poi.fecha_creacion,
    poi.color,
    poi.estado_operacion_creacion
   FROM ((public.puntos_interes poi
     LEFT JOIN public.usuario u ON ((u.id_usuario = poi.id_usuario)))
     LEFT JOIN public.personal p ON ((p.id_personal = poi.id_personal)));


--
-- Name: v_stock_operacion_equipo; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.v_stock_operacion_equipo AS
 SELECT oe.id_operacion,
    oe.id_equipo,
    e.numero_serie,
    e.nombre,
    e.categoria,
    oe.cantidad AS reservado_operacion,
    COALESCE(( SELECT sum(ge.cantidad) AS sum
           FROM public.grupo_equipo ge
          WHERE ((ge.id_operacion = oe.id_operacion) AND (ge.id_equipo = oe.id_equipo))), (0)::bigint) AS repartido_a_grupos,
    (oe.cantidad - COALESCE(( SELECT sum(ge.cantidad) AS sum
           FROM public.grupo_equipo ge
          WHERE ((ge.id_operacion = oe.id_operacion) AND (ge.id_equipo = oe.id_equipo))), (0)::bigint)) AS restante_sin_repartir
   FROM (public.operacion_equipo oe
     JOIN public.equipo e ON ((e.id_equipo = oe.id_equipo)));


--
-- Name: v_ultima_posicion_dispositivo; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.v_ultima_posicion_dispositivo AS
 SELECT DISTINCT ON (td.id_operacion, td.id_dispositivo) td.id_tracking,
    td.id_operacion,
    td.id_dispositivo,
    d.imagen_disp,
    d.tipo,
    d.marca,
    d.modelo,
    d.numero_telefono,
    d.imei,
    d.numero_serie,
    d.sistema_operativo,
    d.identificador_app,
    d.estado AS dispositivo_estado,
    od.id_personal,
    p.apodo AS personal_apodo,
    p.nombre AS personal_nombre,
    p.apellido AS personal_apellido,
    p.puesto AS personal_puesto,
    td.latitud,
    td.longitud,
    td.altitud,
    td.velocidad_kmh,
    td.rumbo_grados,
    td.precision_m,
    td.bateria_pct,
    td.serial_dispositivo,
    td."timestamp" AS ultima_actualizacion,
    td.estado_operacion_creacion
   FROM (((public.tracking_dispositivo td
     JOIN public.dispositivo d ON ((d.id_dispositivo = td.id_dispositivo)))
     LEFT JOIN public.operacion_dispositivo od ON (((od.id_operacion = td.id_operacion) AND (od.id_dispositivo = td.id_dispositivo) AND (od.estado_asignacion = 'ASIGNADO'::text) AND (od.fecha_devolucion IS NULL))))
     LEFT JOIN public.personal p ON ((p.id_personal = od.id_personal)))
  ORDER BY td.id_operacion, td.id_dispositivo, td."timestamp" DESC;


--
-- Name: v_ultima_posicion_equipo; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.v_ultima_posicion_equipo AS
 SELECT DISTINCT ON (te.id_operacion, te.id_equipo) te.id_tracking,
    te.id_operacion,
    te.id_equipo,
    e.numero_serie,
    e.nombre,
    e.categoria,
    e.estado,
    ec.marca,
    ec.modelo,
    et.tipo_tactico,
        CASE
            WHEN (upper(COALESCE(e.categoria, ''::text)) = 'COMUNICACION'::text) THEN COALESCE(NULLIF(TRIM(BOTH FROM concat_ws(' '::text, ec.marca, ec.modelo)), ''::text), 'Equipo de comunicacion'::text)
            WHEN (upper(COALESCE(e.categoria, ''::text)) = 'TACTICO'::text) THEN COALESCE(NULLIF(TRIM(BOTH FROM et.tipo_tactico), ''::text), 'Equipo tactico'::text)
            ELSE COALESCE(NULLIF(TRIM(BOTH FROM e.categoria), ''::text), 'Equipo'::text)
        END AS tipo_equipo,
    te.latitud,
    te.longitud,
    te.altitud,
    te.velocidad_kmh,
    te.rumbo_grados,
    te.precision_m,
    te.bateria_pct,
    te.conectado,
    te.dron_encendido,
    te.modo_vuelo,
    te.pitch_grados,
    te.roll_grados,
    te.satelites,
    te.tiempo_vuelo_s,
    te.serial_dispositivo,
    te."timestamp" AS ultima_actualizacion,
    te.estado_operacion_creacion
   FROM (((public.tracking_equipo te
     JOIN public.equipo e ON ((e.id_equipo = te.id_equipo)))
     LEFT JOIN public.equipo_comunicacion ec ON ((ec.id_equipo = e.id_equipo)))
     LEFT JOIN public.equipo_tactico et ON ((et.id_equipo = e.id_equipo)))
  ORDER BY te.id_operacion, te.id_equipo, te."timestamp" DESC;


--
-- Name: v_ultimos_signos_vitales_personal; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.v_ultimos_signos_vitales_personal AS
 SELECT DISTINCT ON (svp.id_operacion, svp.id_personal) svp.id_signo_vital,
    svp.id_operacion,
    svp.id_personal,
    p.apodo,
    p.nombre,
    p.apellido,
    p.rol,
    svp.frecuencia_cardiaca_bpm,
    svp.frecuencia_cardiaca_bpm AS frecuencia_cardiaca,
    svp.frecuencia_cardiaca_bpm AS fc,
    svp.frecuencia_cardiaca_bpm AS heart_rate,
    svp.oxigenacion_spo2,
    svp.oxigenacion_spo2 AS spo2,
    svp.temperatura_c,
    svp.frecuencia_respiratoria_rpm,
    svp.presion_sistolica_mmhg,
    svp.presion_diastolica_mmhg,
    svp.pasos,
    svp.presion_barometrica_hpa,
    svp.presion_barometrica_hpa AS barometro,
    svp.presion_barometrica_hpa AS baro,
    svp.bateria_pct,
    svp.bateria_pct AS bateria,
    svp.latitud,
    svp.longitud,
    svp.dispositivo_id,
    svp.origen,
    svp.metadata,
    svp."timestamp" AS ultima_actualizacion,
    svp."timestamp" AS signos_actualizacion,
    svp.estado_operacion_creacion
   FROM (public.signos_vitales_personal svp
     JOIN public.personal p ON ((p.id_personal = svp.id_personal)))
  ORDER BY svp.id_operacion, svp.id_personal, svp."timestamp" DESC, svp.id_signo_vital DESC;


--
-- Name: v_ultima_posicion_personal; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.v_ultima_posicion_personal AS
 SELECT DISTINCT ON (tp.id_operacion, tp.id_personal) tp.id_operacion,
    tp.id_personal,
    p.apodo,
    p.rol,
    tp.latitud,
    tp.longitud,
    tp.altitud,
    tp.velocidad_kmh,
    tp.rumbo_grados,
    tp.precision_m,
    tp.fuente_tracking,
    tp.dispositivos_fuente,
    tp.confianza_tracking,
    tp."timestamp" AS ultima_actualizacion,
    tp.estado_operacion_creacion,
    sv.frecuencia_cardiaca_bpm,
    sv.frecuencia_cardiaca,
    sv.fc,
    sv.heart_rate,
    sv.oxigenacion_spo2,
    sv.spo2,
    sv.temperatura_c,
    sv.frecuencia_respiratoria_rpm,
    sv.presion_sistolica_mmhg,
    sv.presion_diastolica_mmhg,
    sv.pasos,
    sv.presion_barometrica_hpa,
    sv.barometro,
    sv.baro,
    sv.bateria_pct,
    sv.bateria,
    sv.signos_actualizacion
   FROM ((public.tracking_personal tp
     JOIN public.personal p ON ((p.id_personal = tp.id_personal)))
     LEFT JOIN public.v_ultimos_signos_vitales_personal sv ON (((sv.id_operacion = tp.id_operacion) AND (sv.id_personal = tp.id_personal))))
  ORDER BY tp.id_operacion, tp.id_personal, tp."timestamp" DESC;


--
-- Name: v_ultima_posicion_vehiculo; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.v_ultima_posicion_vehiculo AS
 SELECT DISTINCT ON (tv.id_operacion, tv.id_vehiculo) tv.id_operacion,
    tv.id_vehiculo,
    v.codigo_interno,
    v.tipo,
    tv.latitud,
    tv.longitud,
    tv.altitud,
    tv.velocidad_kmh,
    tv.rumbo_grados,
    tv.precision_m,
    tv."timestamp" AS ultima_actualizacion,
    tv.estado_operacion_creacion
   FROM (public.tracking_vehiculo tv
     JOIN public.vehiculo v ON ((v.id_vehiculo = tv.id_vehiculo)))
  ORDER BY tv.id_operacion, tv.id_vehiculo, tv."timestamp" DESC;


--
-- Name: v_uso_equipo_operacion_detalle; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.v_uso_equipo_operacion_detalle AS
 SELECT ueo.id_uso_equipo_operacion,
    ueo.id_operacion,
    ueo.id_equipo,
    e.numero_serie AS equipo_serie,
    e.nombre AS equipo_nombre,
    e.categoria AS equipo_categoria,
    ueo.cantidad,
        CASE
            WHEN (ueo.id_grupo_operacion IS NOT NULL) THEN 'GRUPO'::text
            WHEN (ueo.id_vehiculo_contexto IS NOT NULL) THEN 'VEHICULO'::text
            ELSE 'PERSONAL'::text
        END AS tipo_destino,
    ueo.id_personal,
    p.rol AS personal_rol,
    p.apodo AS personal_apodo,
    p.nombre AS personal_nombre,
    p.apellido AS personal_apellido,
    ueo.id_vehiculo_contexto,
    v.codigo_interno AS vehiculo_codigo,
    v.alias AS vehiculo_alias,
    v.tipo AS vehiculo_tipo,
    ueo.id_grupo_operacion,
    g.nombre AS grupo_nombre,
    g.apodo AS grupo_apodo,
        CASE
            WHEN (ueo.id_grupo_operacion IS NOT NULL) THEN COALESCE(g.apodo, g.nombre)
            WHEN (ueo.id_vehiculo_contexto IS NOT NULL) THEN COALESCE(v.alias, v.codigo_interno)
            ELSE COALESCE(p.apodo, ((p.nombre || ' '::text) || p.apellido))
        END AS destino_nombre,
    ueo.fecha_asignacion,
    ueo.fecha_devolucion,
    ueo.asignado_por,
    ueo.notas
   FROM ((((public.uso_equipo_operacion ueo
     JOIN public.equipo e ON ((e.id_equipo = ueo.id_equipo)))
     LEFT JOIN public.personal p ON ((p.id_personal = ueo.id_personal)))
     LEFT JOIN public.vehiculo v ON ((v.id_vehiculo = ueo.id_vehiculo_contexto)))
     LEFT JOIN public.grupo_operacion g ON ((g.id_grupo_operacion = ueo.id_grupo_operacion)));


--
-- Name: vehiculo_equipo; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.vehiculo_equipo (
    id_vehiculo integer NOT NULL,
    id_equipo integer NOT NULL,
    cantidad integer DEFAULT 1 NOT NULL,
    estado public.estado_instalacion_enum DEFAULT 'INSTALADO'::public.estado_instalacion_enum NOT NULL,
    fecha_instalacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_retiro timestamp with time zone,
    CONSTRAINT vehiculo_equipo_cantidad_check CHECK ((cantidad > 0)),
    CONSTRAINT vehiculo_equipo_check CHECK (((fecha_retiro IS NULL) OR (fecha_retiro >= fecha_instalacion)))
);


--
-- Name: vehiculo_id_vehiculo_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.vehiculo_id_vehiculo_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: vehiculo_id_vehiculo_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.vehiculo_id_vehiculo_seq OWNED BY public.vehiculo.id_vehiculo;


--
-- Name: zona_operacion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.zona_operacion (
    id_zona integer NOT NULL,
    id_operacion integer NOT NULL,
    nombre text DEFAULT 'Zona principal'::text NOT NULL,
    geometria jsonb NOT NULL,
    centroide_lat numeric(8,5) NOT NULL,
    centroide_lon numeric(9,5) NOT NULL,
    zoom_inicial integer DEFAULT 8000 NOT NULL,
    color text DEFAULT '#3b82f6'::text NOT NULL,
    creado_por integer NOT NULL,
    fecha_creacion timestamp with time zone DEFAULT now() NOT NULL,
    fecha_actualizacion timestamp with time zone DEFAULT now() NOT NULL,
    estado_operacion_creacion public.estado_operacion_enum,
    CONSTRAINT chk_zona_color_hex CHECK ((color ~* '^#[0-9A-F]{6}$'::text)),
    CONSTRAINT chk_zona_lat CHECK (((centroide_lat >= ('-90'::integer)::numeric) AND (centroide_lat <= (90)::numeric))),
    CONSTRAINT chk_zona_lon CHECK (((centroide_lon >= ('-180'::integer)::numeric) AND (centroide_lon <= (180)::numeric))),
    CONSTRAINT chk_zona_zoom CHECK (((zoom_inicial >= 100) AND (zoom_inicial <= 2000000)))
);


--
-- Name: zona_operacion_id_zona_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.zona_operacion_id_zona_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: zona_operacion_id_zona_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.zona_operacion_id_zona_seq OWNED BY public.zona_operacion.id_zona;


--
-- Name: area_interes id_area; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.area_interes ALTER COLUMN id_area SET DEFAULT nextval('public.area_interes_id_area_seq'::regclass);


--
-- Name: aviso_operacion id_aviso; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.aviso_operacion ALTER COLUMN id_aviso SET DEFAULT nextval('public.aviso_operacion_id_aviso_seq'::regclass);


--
-- Name: chat_operacion id_chat; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.chat_operacion ALTER COLUMN id_chat SET DEFAULT nextval('public.chat_operacion_id_chat_seq'::regclass);


--
-- Name: dibujo_libre_operacion id_dibujo; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.dibujo_libre_operacion ALTER COLUMN id_dibujo SET DEFAULT nextval('public.dibujo_libre_operacion_id_dibujo_seq'::regclass);


--
-- Name: dispositivo id_dispositivo; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.dispositivo ALTER COLUMN id_dispositivo SET DEFAULT nextval('public.dispositivo_id_dispositivo_seq'::regclass);


--
-- Name: equipo id_equipo; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.equipo ALTER COLUMN id_equipo SET DEFAULT nextval('public.equipo_id_equipo_seq'::regclass);


--
-- Name: grupo_operacion id_grupo_operacion; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_operacion ALTER COLUMN id_grupo_operacion SET DEFAULT nextval('public.grupo_operacion_id_grupo_operacion_seq'::regclass);


--
-- Name: marca_edificio id_marca; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.marca_edificio ALTER COLUMN id_marca SET DEFAULT nextval('public.marca_edificio_id_marca_seq'::regclass);


--
-- Name: media_stream_recording id_recording; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.media_stream_recording ALTER COLUMN id_recording SET DEFAULT nextval('public.media_stream_recording_id_recording_seq'::regclass);


--
-- Name: media_stream_session id_stream; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.media_stream_session ALTER COLUMN id_stream SET DEFAULT nextval('public.media_stream_session_id_stream_seq'::regclass);


--
-- Name: mensaje_chat id_mensaje; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.mensaje_chat ALTER COLUMN id_mensaje SET DEFAULT nextval('public.mensaje_chat_id_mensaje_seq'::regclass);


--
-- Name: novedad_operacion id_novedad; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.novedad_operacion ALTER COLUMN id_novedad SET DEFAULT nextval('public.novedad_operacion_id_novedad_seq'::regclass);


--
-- Name: operacion id_operacion; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion ALTER COLUMN id_operacion SET DEFAULT nextval('public.operacion_id_operacion_seq'::regclass);


--
-- Name: operacion_cuadricula id_cuadricula; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_cuadricula ALTER COLUMN id_cuadricula SET DEFAULT nextval('public.operacion_cuadricula_id_cuadricula_seq'::regclass);


--
-- Name: operacion_equipo id_operacion_equipo; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_equipo ALTER COLUMN id_operacion_equipo SET DEFAULT nextval('public.operacion_equipo_id_operacion_equipo_seq'::regclass);


--
-- Name: operacion_evento id_evento; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_evento ALTER COLUMN id_evento SET DEFAULT nextval('public.operacion_evento_id_evento_seq'::regclass);


--
-- Name: participante_chat id_participante; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.participante_chat ALTER COLUMN id_participante SET DEFAULT nextval('public.participante_chat_id_participante_seq'::regclass);


--
-- Name: personal id_personal; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal ALTER COLUMN id_personal SET DEFAULT nextval('public.personal_id_personal_seq'::regclass);


--
-- Name: ptt_asignacion id_ptt; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ptt_asignacion ALTER COLUMN id_ptt SET DEFAULT nextval('public.ptt_asignacion_id_ptt_seq'::regclass);


--
-- Name: ptt_assignment id_ptt_assignment; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ptt_assignment ALTER COLUMN id_ptt_assignment SET DEFAULT nextval('public.ptt_assignment_id_ptt_assignment_seq'::regclass);


--
-- Name: puntos_interes id_poi; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.puntos_interes ALTER COLUMN id_poi SET DEFAULT nextval('public.puntos_interes_id_poi_seq'::regclass);


--
-- Name: ruta_navegacion id_ruta; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ruta_navegacion ALTER COLUMN id_ruta SET DEFAULT nextval('public.ruta_navegacion_id_ruta_seq'::regclass);


--
-- Name: ruta_operacion id_ruta; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ruta_operacion ALTER COLUMN id_ruta SET DEFAULT nextval('public.ruta_operacion_id_ruta_seq'::regclass);


--
-- Name: signos_vitales_personal id_signo_vital; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.signos_vitales_personal ALTER COLUMN id_signo_vital SET DEFAULT nextval('public.signos_vitales_personal_id_signo_vital_seq'::regclass);


--
-- Name: tracking_dispositivo id_tracking; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tracking_dispositivo ALTER COLUMN id_tracking SET DEFAULT nextval('public.tracking_dispositivo_id_tracking_seq'::regclass);


--
-- Name: tracking_equipo id_tracking; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tracking_equipo ALTER COLUMN id_tracking SET DEFAULT nextval('public.tracking_equipo_id_tracking_seq'::regclass);


--
-- Name: tracking_personal id_tracking; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tracking_personal ALTER COLUMN id_tracking SET DEFAULT nextval('public.tracking_personal_id_tracking_seq'::regclass);


--
-- Name: tracking_sedam id_tracking; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tracking_sedam ALTER COLUMN id_tracking SET DEFAULT nextval('public.tracking_sedam_id_tracking_seq'::regclass);


--
-- Name: tracking_vehiculo id_tracking; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tracking_vehiculo ALTER COLUMN id_tracking SET DEFAULT nextval('public.tracking_vehiculo_id_tracking_seq'::regclass);


--
-- Name: uso_equipo_operacion id_uso_equipo_operacion; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.uso_equipo_operacion ALTER COLUMN id_uso_equipo_operacion SET DEFAULT nextval('public.uso_equipo_operacion_id_uso_equipo_operacion_seq'::regclass);


--
-- Name: usuario id_usuario; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.usuario ALTER COLUMN id_usuario SET DEFAULT nextval('public.usuario_id_usuario_seq'::regclass);


--
-- Name: vehiculo id_vehiculo; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehiculo ALTER COLUMN id_vehiculo SET DEFAULT nextval('public.vehiculo_id_vehiculo_seq'::regclass);


--
-- Name: zona_operacion id_zona; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.zona_operacion ALTER COLUMN id_zona SET DEFAULT nextval('public.zona_operacion_id_zona_seq'::regclass);


--
-- Name: area_interes area_interes_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.area_interes
    ADD CONSTRAINT area_interes_pkey PRIMARY KEY (id_area);


--
-- Name: asignacion_operacion_personal asignacion_operacion_personal_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.asignacion_operacion_personal
    ADD CONSTRAINT asignacion_operacion_personal_pkey PRIMARY KEY (id_operacion, id_personal);


--
-- Name: aviso_operacion aviso_operacion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.aviso_operacion
    ADD CONSTRAINT aviso_operacion_pkey PRIMARY KEY (id_aviso);


--
-- Name: chat_operacion chat_operacion_id_operacion_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.chat_operacion
    ADD CONSTRAINT chat_operacion_id_operacion_key UNIQUE (id_operacion);


--
-- Name: chat_operacion chat_operacion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.chat_operacion
    ADD CONSTRAINT chat_operacion_pkey PRIMARY KEY (id_chat);


--
-- Name: dibujo_libre_operacion dibujo_libre_operacion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.dibujo_libre_operacion
    ADD CONSTRAINT dibujo_libre_operacion_pkey PRIMARY KEY (id_dibujo);


--
-- Name: dispositivo dispositivo_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.dispositivo
    ADD CONSTRAINT dispositivo_pkey PRIMARY KEY (id_dispositivo);


--
-- Name: equipo_comunicacion equipo_comunicacion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.equipo_comunicacion
    ADD CONSTRAINT equipo_comunicacion_pkey PRIMARY KEY (id_equipo);


--
-- Name: equipo equipo_numero_serie_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.equipo
    ADD CONSTRAINT equipo_numero_serie_key UNIQUE (numero_serie);


--
-- Name: equipo equipo_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.equipo
    ADD CONSTRAINT equipo_pkey PRIMARY KEY (id_equipo);


--
-- Name: equipo_tactico equipo_tactico_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.equipo_tactico
    ADD CONSTRAINT equipo_tactico_pkey PRIMARY KEY (id_equipo);


--
-- Name: geo_mensaje geo_mensaje_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.geo_mensaje
    ADD CONSTRAINT geo_mensaje_pkey PRIMARY KEY (id_operacion, id_geo_msg, fecha_creacion);


--
-- Name: grupo_equipo grupo_equipo_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_equipo
    ADD CONSTRAINT grupo_equipo_pkey PRIMARY KEY (id_grupo_operacion, id_equipo);


--
-- Name: grupo_operacion grupo_operacion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_operacion
    ADD CONSTRAINT grupo_operacion_pkey PRIMARY KEY (id_grupo_operacion);


--
-- Name: grupo_personal grupo_personal_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_personal
    ADD CONSTRAINT grupo_personal_pkey PRIMARY KEY (id_grupo_operacion, id_personal);


--
-- Name: grupo_vehiculo grupo_vehiculo_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_vehiculo
    ADD CONSTRAINT grupo_vehiculo_pkey PRIMARY KEY (id_grupo_operacion, id_vehiculo, id_personal);


--
-- Name: marca_edificio marca_edificio_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.marca_edificio
    ADD CONSTRAINT marca_edificio_pkey PRIMARY KEY (id_marca);


--
-- Name: media_stream_recording media_stream_recording_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.media_stream_recording
    ADD CONSTRAINT media_stream_recording_pkey PRIMARY KEY (id_recording);


--
-- Name: media_stream_session media_stream_session_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.media_stream_session
    ADD CONSTRAINT media_stream_session_pkey PRIMARY KEY (id_stream);


--
-- Name: media_stream_session media_stream_session_stream_key_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.media_stream_session
    ADD CONSTRAINT media_stream_session_stream_key_key UNIQUE (stream_key);


--
-- Name: mensaje_chat mensaje_chat_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.mensaje_chat
    ADD CONSTRAINT mensaje_chat_pkey PRIMARY KEY (id_mensaje);


--
-- Name: novedad_operacion novedad_operacion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.novedad_operacion
    ADD CONSTRAINT novedad_operacion_pkey PRIMARY KEY (id_novedad);


--
-- Name: operacion operacion_codigo_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion
    ADD CONSTRAINT operacion_codigo_key UNIQUE (codigo);


--
-- Name: operacion_cuadricula operacion_cuadricula_id_operacion_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_cuadricula
    ADD CONSTRAINT operacion_cuadricula_id_operacion_key UNIQUE (id_operacion);


--
-- Name: operacion_cuadricula operacion_cuadricula_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_cuadricula
    ADD CONSTRAINT operacion_cuadricula_pkey PRIMARY KEY (id_cuadricula);


--
-- Name: operacion_dispositivo operacion_dispositivo_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_dispositivo
    ADD CONSTRAINT operacion_dispositivo_pkey PRIMARY KEY (id_operacion, id_dispositivo);


--
-- Name: operacion_equipo operacion_equipo_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_equipo
    ADD CONSTRAINT operacion_equipo_pkey PRIMARY KEY (id_operacion_equipo);


--
-- Name: operacion_evento operacion_evento_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_evento
    ADD CONSTRAINT operacion_evento_pkey PRIMARY KEY (id_evento);


--
-- Name: operacion operacion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion
    ADD CONSTRAINT operacion_pkey PRIMARY KEY (id_operacion);


--
-- Name: participante_chat participante_chat_id_chat_id_personal_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.participante_chat
    ADD CONSTRAINT participante_chat_id_chat_id_personal_key UNIQUE (id_chat, id_personal);


--
-- Name: participante_chat participante_chat_id_chat_id_usuario_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.participante_chat
    ADD CONSTRAINT participante_chat_id_chat_id_usuario_key UNIQUE (id_chat, id_usuario);


--
-- Name: participante_chat participante_chat_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.participante_chat
    ADD CONSTRAINT participante_chat_pkey PRIMARY KEY (id_participante);


--
-- Name: personal personal_apodo_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal
    ADD CONSTRAINT personal_apodo_key UNIQUE (apodo);


--
-- Name: personal_equipo personal_equipo_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_equipo
    ADD CONSTRAINT personal_equipo_pkey PRIMARY KEY (id_personal, id_equipo);


--
-- Name: personal personal_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal
    ADD CONSTRAINT personal_pkey PRIMARY KEY (id_personal);


--
-- Name: personal personal_username_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal
    ADD CONSTRAINT personal_username_key UNIQUE (username);


--
-- Name: mando_operacion pk_mando_operacion; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.mando_operacion
    ADD CONSTRAINT pk_mando_operacion PRIMARY KEY (id_operacion, id_cell);


--
-- Name: ptt_asignacion ptt_asignacion_alias_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ptt_asignacion
    ADD CONSTRAINT ptt_asignacion_alias_key UNIQUE (alias);


--
-- Name: ptt_asignacion ptt_asignacion_direccion_bluetooth_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ptt_asignacion
    ADD CONSTRAINT ptt_asignacion_direccion_bluetooth_key UNIQUE (direccion_bluetooth);


--
-- Name: ptt_asignacion ptt_asignacion_id_personal_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ptt_asignacion
    ADD CONSTRAINT ptt_asignacion_id_personal_key UNIQUE (id_personal);


--
-- Name: ptt_asignacion ptt_asignacion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ptt_asignacion
    ADD CONSTRAINT ptt_asignacion_pkey PRIMARY KEY (id_ptt);


--
-- Name: ptt_assignment ptt_assignment_bluetooth_address_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ptt_assignment
    ADD CONSTRAINT ptt_assignment_bluetooth_address_key UNIQUE (bluetooth_address);


--
-- Name: ptt_assignment ptt_assignment_owner_table_owner_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ptt_assignment
    ADD CONSTRAINT ptt_assignment_owner_table_owner_id_key UNIQUE (owner_table, owner_id);


--
-- Name: ptt_assignment ptt_assignment_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ptt_assignment
    ADD CONSTRAINT ptt_assignment_pkey PRIMARY KEY (id_ptt_assignment);


--
-- Name: puntos_interes puntos_interes_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.puntos_interes
    ADD CONSTRAINT puntos_interes_pkey PRIMARY KEY (id_poi);


--
-- Name: ruta_navegacion ruta_navegacion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ruta_navegacion
    ADD CONSTRAINT ruta_navegacion_pkey PRIMARY KEY (id_ruta);


--
-- Name: ruta_operacion ruta_operacion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ruta_operacion
    ADD CONSTRAINT ruta_operacion_pkey PRIMARY KEY (id_ruta);


--
-- Name: signos_vitales_personal signos_vitales_personal_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.signos_vitales_personal
    ADD CONSTRAINT signos_vitales_personal_pkey PRIMARY KEY (id_signo_vital);


--
-- Name: tracking_dispositivo tracking_dispositivo_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tracking_dispositivo
    ADD CONSTRAINT tracking_dispositivo_pkey PRIMARY KEY (id_tracking);


--
-- Name: tracking_equipo tracking_equipo_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tracking_equipo
    ADD CONSTRAINT tracking_equipo_pkey PRIMARY KEY (id_tracking);


--
-- Name: tracking_personal tracking_personal_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tracking_personal
    ADD CONSTRAINT tracking_personal_pkey PRIMARY KEY (id_tracking);


--
-- Name: tracking_sedam tracking_sedam_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tracking_sedam
    ADD CONSTRAINT tracking_sedam_pkey PRIMARY KEY (id_tracking);


--
-- Name: tracking_vehiculo tracking_vehiculo_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tracking_vehiculo
    ADD CONSTRAINT tracking_vehiculo_pkey PRIMARY KEY (id_tracking);


--
-- Name: grupo_operacion uq_grupo_operacion_nombre; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_operacion
    ADD CONSTRAINT uq_grupo_operacion_nombre UNIQUE (id_operacion, nombre);


--
-- Name: grupo_operacion uq_grupo_operacion_operacion_grupo; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_operacion
    ADD CONSTRAINT uq_grupo_operacion_operacion_grupo UNIQUE (id_operacion, id_grupo_operacion);


--
-- Name: operacion_equipo uq_operacion_equipo; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_equipo
    ADD CONSTRAINT uq_operacion_equipo UNIQUE (id_operacion, id_equipo);


--
-- Name: uso_equipo_operacion uso_equipo_operacion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.uso_equipo_operacion
    ADD CONSTRAINT uso_equipo_operacion_pkey PRIMARY KEY (id_uso_equipo_operacion);


--
-- Name: usuario usuario_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.usuario
    ADD CONSTRAINT usuario_pkey PRIMARY KEY (id_usuario);


--
-- Name: usuario usuario_username_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.usuario
    ADD CONSTRAINT usuario_username_key UNIQUE (username);


--
-- Name: vehiculo vehiculo_codigo_interno_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehiculo
    ADD CONSTRAINT vehiculo_codigo_interno_key UNIQUE (codigo_interno);


--
-- Name: vehiculo_equipo vehiculo_equipo_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehiculo_equipo
    ADD CONSTRAINT vehiculo_equipo_pkey PRIMARY KEY (id_vehiculo, id_equipo);


--
-- Name: vehiculo_operacion vehiculo_operacion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehiculo_operacion
    ADD CONSTRAINT vehiculo_operacion_pkey PRIMARY KEY (id_operacion, id_vehiculo, id_personal);


--
-- Name: vehiculo vehiculo_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehiculo
    ADD CONSTRAINT vehiculo_pkey PRIMARY KEY (id_vehiculo);


--
-- Name: zona_operacion zona_operacion_id_operacion_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.zona_operacion
    ADD CONSTRAINT zona_operacion_id_operacion_key UNIQUE (id_operacion);


--
-- Name: zona_operacion zona_operacion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.zona_operacion
    ADD CONSTRAINT zona_operacion_pkey PRIMARY KEY (id_zona);


--
-- Name: idx_aop_estado_operacion_creacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_aop_estado_operacion_creacion ON public.asignacion_operacion_personal USING btree (id_operacion, estado_operacion_creacion);


--
-- Name: idx_area_estado; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_area_estado ON public.area_interes USING btree (id_operacion, estado);


--
-- Name: idx_area_estado_operacion_creacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_area_estado_operacion_creacion ON public.area_interes USING btree (id_operacion, estado_operacion_creacion);


--
-- Name: idx_area_operacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_area_operacion ON public.area_interes USING btree (id_operacion);


--
-- Name: idx_asig_op_personal; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_asig_op_personal ON public.asignacion_operacion_personal USING btree (id_personal);


--
-- Name: idx_aviso_estado_operacion_creacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_aviso_estado_operacion_creacion ON public.aviso_operacion USING btree (id_operacion, estado_operacion_creacion);


--
-- Name: idx_aviso_operacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_aviso_operacion ON public.aviso_operacion USING btree (id_operacion, fecha_envio DESC);


--
-- Name: idx_aviso_receptor_personal; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_aviso_receptor_personal ON public.aviso_operacion USING btree (id_personal_receptor) WHERE (id_personal_receptor IS NOT NULL);


--
-- Name: idx_aviso_receptor_usuario; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_aviso_receptor_usuario ON public.aviso_operacion USING btree (id_usuario_receptor) WHERE (id_usuario_receptor IS NOT NULL);


--
-- Name: idx_dibujo_estado_operacion_creacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dibujo_estado_operacion_creacion ON public.dibujo_libre_operacion USING btree (id_operacion, estado_operacion_creacion);


--
-- Name: idx_dibujo_libre_operacion_activo; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dibujo_libre_operacion_activo ON public.dibujo_libre_operacion USING btree (id_operacion, activo, fecha_creacion DESC);


--
-- Name: idx_dispositivo_tipo_estado; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dispositivo_tipo_estado ON public.dispositivo USING btree (tipo, estado);


--
-- Name: idx_grupo_operacion_padre; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_grupo_operacion_padre ON public.grupo_operacion USING btree (id_grupo_padre);


--
-- Name: idx_mando_operacion_cell; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mando_operacion_cell ON public.mando_operacion USING btree (id_operacion, id_cell);


--
-- Name: idx_mando_operacion_cet; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mando_operacion_cet ON public.mando_operacion USING btree (id_operacion, id_cet);


--
-- Name: idx_marca_edificio_operacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_marca_edificio_operacion ON public.marca_edificio USING btree (id_operacion);


--
-- Name: idx_marca_edificio_tipo; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_marca_edificio_tipo ON public.marca_edificio USING btree (id_operacion, tipo_estructura);


--
-- Name: idx_marca_estado_operacion_creacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_marca_estado_operacion_creacion ON public.marca_edificio USING btree (id_operacion, estado_operacion_creacion);


--
-- Name: idx_media_stream_recording_estado_operacion_creacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_media_stream_recording_estado_operacion_creacion ON public.media_stream_recording USING btree (id_operacion, estado_operacion_creacion);


--
-- Name: idx_media_stream_recording_stream; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_media_stream_recording_stream ON public.media_stream_recording USING btree (id_stream, created_at DESC);


--
-- Name: idx_media_stream_session_dispositivo; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_media_stream_session_dispositivo ON public.media_stream_session USING btree (id_operacion, id_dispositivo, status);


--
-- Name: idx_media_stream_session_equipo; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_media_stream_session_equipo ON public.media_stream_session USING btree (id_operacion, id_equipo, status);


--
-- Name: idx_media_stream_session_estado_operacion_creacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_media_stream_session_estado_operacion_creacion ON public.media_stream_session USING btree (id_operacion, estado_operacion_creacion);


--
-- Name: idx_media_stream_session_operacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_media_stream_session_operacion ON public.media_stream_session USING btree (id_operacion, status, started_at DESC);


--
-- Name: idx_mensaje_estado_operacion_creacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mensaje_estado_operacion_creacion ON public.mensaje_chat USING btree (estado_operacion_creacion);


--
-- Name: idx_novedad_operacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_novedad_operacion ON public.novedad_operacion USING btree (id_operacion, fecha_registro DESC);


--
-- Name: idx_oe_estado_operacion_creacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_oe_estado_operacion_creacion ON public.operacion_equipo USING btree (id_operacion, estado_operacion_creacion);


--
-- Name: idx_op_eq_busqueda; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_op_eq_busqueda ON public.operacion_equipo USING btree (id_operacion, id_equipo);


--
-- Name: idx_operacion_cuadricula_operacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_operacion_cuadricula_operacion ON public.operacion_cuadricula USING btree (id_operacion);


--
-- Name: idx_operacion_dispositivo_activo; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_operacion_dispositivo_activo ON public.operacion_dispositivo USING btree (id_dispositivo, id_operacion) WHERE ((estado_asignacion = 'ASIGNADO'::text) AND (fecha_devolucion IS NULL));


--
-- Name: idx_operacion_dispositivo_estado_creacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_operacion_dispositivo_estado_creacion ON public.operacion_dispositivo USING btree (id_operacion, estado_operacion_creacion);


--
-- Name: idx_operacion_dispositivo_operacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_operacion_dispositivo_operacion ON public.operacion_dispositivo USING btree (id_operacion);


--
-- Name: idx_operacion_dispositivo_personal; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_operacion_dispositivo_personal ON public.operacion_dispositivo USING btree (id_personal);


--
-- Name: idx_operacion_evento_entidad; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_operacion_evento_entidad ON public.operacion_evento USING btree (id_operacion, entidad_tipo, entidad_id);


--
-- Name: idx_operacion_evento_op_time; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_operacion_evento_op_time ON public.operacion_evento USING btree (id_operacion, occurred_at, id_evento);


--
-- Name: idx_operacion_id_cut; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_operacion_id_cut ON public.operacion USING btree (id_cut);


--
-- Name: idx_poi_estado_operacion_creacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_poi_estado_operacion_creacion ON public.puntos_interes USING btree (id_operacion, estado_operacion_creacion);


--
-- Name: idx_poi_operacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_poi_operacion ON public.puntos_interes USING btree (id_operacion);


--
-- Name: idx_poi_personal; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_poi_personal ON public.puntos_interes USING btree (id_personal);


--
-- Name: idx_poi_personal_nombre; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_poi_personal_nombre ON public.puntos_interes USING btree (id_personal, id_operacion, nombre) WHERE ((id_personal IS NOT NULL) AND (activo = true));


--
-- Name: idx_poi_usuario; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_poi_usuario ON public.puntos_interes USING btree (id_usuario);


--
-- Name: idx_poi_usuario_nombre; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_poi_usuario_nombre ON public.puntos_interes USING btree (id_usuario, id_operacion, nombre) WHERE ((id_usuario IS NOT NULL) AND (activo = true));


--
-- Name: idx_ruta_estado_operacion_creacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ruta_estado_operacion_creacion ON public.ruta_operacion USING btree (id_operacion, estado_operacion_creacion);


--
-- Name: idx_ruta_nav_estado_operacion_creacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ruta_nav_estado_operacion_creacion ON public.ruta_navegacion USING btree (id_operacion, estado_operacion_creacion);


--
-- Name: idx_ruta_navegacion_fecha; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ruta_navegacion_fecha ON public.ruta_navegacion USING btree (fecha_creacion DESC);


--
-- Name: idx_ruta_navegacion_op; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ruta_navegacion_op ON public.ruta_navegacion USING btree (id_operacion);


--
-- Name: idx_ruta_operacion_fecha; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ruta_operacion_fecha ON public.ruta_operacion USING btree (id_operacion, fecha_creacion DESC);


--
-- Name: idx_ruta_operacion_id_operacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ruta_operacion_id_operacion ON public.ruta_operacion USING btree (id_operacion);


--
-- Name: idx_svp_estado_operacion_creacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_svp_estado_operacion_creacion ON public.signos_vitales_personal USING btree (id_operacion, estado_operacion_creacion);


--
-- Name: idx_svp_op_per_ts; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_svp_op_per_ts ON public.signos_vitales_personal USING btree (id_operacion, id_personal, "timestamp" DESC);


--
-- Name: idx_svp_ts; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_svp_ts ON public.signos_vitales_personal USING btree ("timestamp" DESC);


--
-- Name: idx_tracking_dispositivo_estado_operacion_creacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tracking_dispositivo_estado_operacion_creacion ON public.tracking_dispositivo USING btree (id_operacion, estado_operacion_creacion);


--
-- Name: idx_tracking_dispositivo_op_disp_ts; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tracking_dispositivo_op_disp_ts ON public.tracking_dispositivo USING btree (id_operacion, id_dispositivo, "timestamp" DESC);


--
-- Name: idx_tracking_dispositivo_ts; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tracking_dispositivo_ts ON public.tracking_dispositivo USING btree ("timestamp" DESC);


--
-- Name: idx_tracking_equipo_estado_operacion_creacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tracking_equipo_estado_operacion_creacion ON public.tracking_equipo USING btree (id_operacion, estado_operacion_creacion);


--
-- Name: idx_tracking_equipo_op_eq_ts; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tracking_equipo_op_eq_ts ON public.tracking_equipo USING btree (id_operacion, id_equipo, "timestamp" DESC);


--
-- Name: idx_tracking_equipo_ts; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tracking_equipo_ts ON public.tracking_equipo USING btree ("timestamp" DESC);


--
-- Name: idx_tracking_personal_estado_operacion_creacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tracking_personal_estado_operacion_creacion ON public.tracking_personal USING btree (id_operacion, estado_operacion_creacion);


--
-- Name: idx_tracking_personal_op_per_ts; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tracking_personal_op_per_ts ON public.tracking_personal USING btree (id_operacion, id_personal, "timestamp" DESC);


--
-- Name: idx_tracking_personal_ts; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tracking_personal_ts ON public.tracking_personal USING btree ("timestamp" DESC);


--
-- Name: idx_tracking_sedam_fecha; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tracking_sedam_fecha ON public.tracking_sedam USING btree (fecha_reporte DESC);


--
-- Name: idx_tracking_sedam_unidad_fecha; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tracking_sedam_unidad_fecha ON public.tracking_sedam USING btree (id_unidad, fecha_reporte DESC);


--
-- Name: idx_tracking_vehiculo_estado_operacion_creacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tracking_vehiculo_estado_operacion_creacion ON public.tracking_vehiculo USING btree (id_operacion, estado_operacion_creacion);


--
-- Name: idx_tracking_vehiculo_op_veh_ts; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tracking_vehiculo_op_veh_ts ON public.tracking_vehiculo USING btree (id_operacion, id_vehiculo, "timestamp" DESC);


--
-- Name: idx_tracking_vehiculo_ts; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tracking_vehiculo_ts ON public.tracking_vehiculo USING btree ("timestamp" DESC);


--
-- Name: idx_uso_eq_op_operacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_uso_eq_op_operacion ON public.uso_equipo_operacion USING btree (id_operacion);


--
-- Name: idx_uso_eq_op_personal; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_uso_eq_op_personal ON public.uso_equipo_operacion USING btree (id_personal);


--
-- Name: idx_veh_op_op; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_veh_op_op ON public.vehiculo_operacion USING btree (id_operacion);


--
-- Name: idx_veh_op_personal; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_veh_op_personal ON public.vehiculo_operacion USING btree (id_personal);


--
-- Name: idx_vo_estado_operacion_creacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_vo_estado_operacion_creacion ON public.vehiculo_operacion USING btree (id_operacion, estado_operacion_creacion);


--
-- Name: idx_zona_estado_operacion_creacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_zona_estado_operacion_creacion ON public.zona_operacion USING btree (id_operacion, estado_operacion_creacion);


--
-- Name: idx_zona_operacion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_zona_operacion ON public.zona_operacion USING btree (id_operacion);


--
-- Name: uq_dispositivo_identificador_app; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_dispositivo_identificador_app ON public.dispositivo USING btree (identificador_app) WHERE ((identificador_app IS NOT NULL) AND (btrim(identificador_app) <> ''::text));


--
-- Name: uq_dispositivo_imei; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_dispositivo_imei ON public.dispositivo USING btree (imei) WHERE ((imei IS NOT NULL) AND (btrim(imei) <> ''::text));


--
-- Name: uq_dispositivo_numero_serie; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_dispositivo_numero_serie ON public.dispositivo USING btree (numero_serie) WHERE ((numero_serie IS NOT NULL) AND (btrim(numero_serie) <> ''::text));


--
-- Name: uq_dispositivo_numero_telefono; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_dispositivo_numero_telefono ON public.dispositivo USING btree (numero_telefono) WHERE ((numero_telefono IS NOT NULL) AND (btrim(numero_telefono) <> ''::text));


--
-- Name: uq_grupo_equipo_unico_por_operacion; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_grupo_equipo_unico_por_operacion ON public.grupo_equipo USING btree (id_operacion, id_equipo);


--
-- Name: uq_media_stream_session_stream_key; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_media_stream_session_stream_key ON public.media_stream_session USING btree (stream_key);


--
-- Name: uq_operacion_nombre_ci; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_operacion_nombre_ci ON public.operacion USING btree (lower(btrim(nombre)));


--
-- Name: uq_uso_equipo_responsable_contexto; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_uso_equipo_responsable_contexto ON public.uso_equipo_operacion USING btree (id_operacion, id_equipo, id_personal, id_grupo_operacion) NULLS NOT DISTINCT;


--
-- Name: asignacion_operacion_personal tr_aop_operacion_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_aop_operacion_modificable BEFORE INSERT OR UPDATE ON public.asignacion_operacion_personal FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: asignacion_operacion_personal tr_aop_sync_participante_chat; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_aop_sync_participante_chat AFTER INSERT OR UPDATE ON public.asignacion_operacion_personal FOR EACH ROW EXECUTE FUNCTION public.fn_sync_participante_chat_por_asignacion();


--
-- Name: area_interes tr_area_interes_touch; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_area_interes_touch BEFORE UPDATE ON public.area_interes FOR EACH ROW EXECUTE FUNCTION public.fn_touch_fecha_actualizacion();


--
-- Name: area_interes tr_area_operacion_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_area_operacion_modificable BEFORE INSERT OR UPDATE ON public.area_interes FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: aviso_operacion tr_aviso_operacion_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_aviso_operacion_modificable BEFORE INSERT OR UPDATE ON public.aviso_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: aviso_operacion tr_aviso_operacion_touch; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_aviso_operacion_touch BEFORE UPDATE ON public.aviso_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_touch_fecha_actualizacion();


--
-- Name: chat_operacion tr_chat_operacion_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_chat_operacion_modificable BEFORE INSERT OR DELETE OR UPDATE ON public.chat_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: chat_operacion tr_chat_operacion_touch; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_chat_operacion_touch BEFORE UPDATE ON public.chat_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_touch_fecha_actualizacion();


--
-- Name: dibujo_libre_operacion tr_dibujo_operacion_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_dibujo_operacion_modificable BEFORE INSERT OR UPDATE ON public.dibujo_libre_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: area_interes tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.area_interes FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: asignacion_operacion_personal tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.asignacion_operacion_personal FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: aviso_operacion tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.aviso_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: chat_operacion tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.chat_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: dibujo_libre_operacion tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.dibujo_libre_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: grupo_equipo tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.grupo_equipo FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: grupo_operacion tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.grupo_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: grupo_personal tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.grupo_personal FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: grupo_vehiculo tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.grupo_vehiculo FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: mando_operacion tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.mando_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: marca_edificio tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.marca_edificio FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: media_stream_recording tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.media_stream_recording FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion_media();


--
-- Name: media_stream_session tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.media_stream_session FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion_media();


--
-- Name: mensaje_chat tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.mensaje_chat FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: novedad_operacion tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.novedad_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: operacion_equipo tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.operacion_equipo FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: operacion_evento tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.operacion_evento FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: puntos_interes tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.puntos_interes FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: ruta_navegacion tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.ruta_navegacion FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: ruta_operacion tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.ruta_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: tracking_dispositivo tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.tracking_dispositivo FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion_tracking_ext();


--
-- Name: tracking_equipo tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.tracking_equipo FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion_tracking_ext();


--
-- Name: tracking_personal tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.tracking_personal FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: tracking_vehiculo tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.tracking_vehiculo FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: uso_equipo_operacion tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.uso_equipo_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: vehiculo_operacion tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.vehiculo_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: zona_operacion tr_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion BEFORE INSERT ON public.zona_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion();


--
-- Name: operacion_dispositivo tr_estado_operacion_creacion_dispositivo; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_estado_operacion_creacion_dispositivo BEFORE INSERT ON public.operacion_dispositivo FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion_dispositivo();


--
-- Name: grupo_equipo tr_ge_operacion_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_ge_operacion_modificable BEFORE INSERT OR UPDATE ON public.grupo_equipo FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: grupo_operacion tr_go_operacion_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_go_operacion_modificable BEFORE INSERT OR UPDATE ON public.grupo_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: grupo_personal tr_gp_operacion_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_gp_operacion_modificable BEFORE INSERT OR UPDATE ON public.grupo_personal FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: grupo_equipo tr_grupo_equipo_op_consistente; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_grupo_equipo_op_consistente BEFORE INSERT OR UPDATE ON public.grupo_equipo FOR EACH ROW EXECUTE FUNCTION public.fn_validar_grupo_operacion_consistente();


--
-- Name: grupo_vehiculo tr_grupo_vehiculo_op_consistente; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_grupo_vehiculo_op_consistente BEFORE INSERT OR UPDATE ON public.grupo_vehiculo FOR EACH ROW EXECUTE FUNCTION public.fn_validar_grupo_operacion_consistente();


--
-- Name: grupo_vehiculo tr_gv_operacion_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_gv_operacion_modificable BEFORE INSERT OR UPDATE ON public.grupo_vehiculo FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: mando_operacion tr_mando_operacion_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_mando_operacion_modificable BEFORE INSERT OR UPDATE ON public.mando_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: marca_edificio tr_marca_edificio_touch; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_marca_edificio_touch BEFORE UPDATE ON public.marca_edificio FOR EACH ROW EXECUTE FUNCTION public.fn_touch_fecha_actualizacion();


--
-- Name: marca_edificio tr_marca_operacion_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_marca_operacion_modificable BEFORE INSERT OR UPDATE ON public.marca_edificio FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: media_stream_session tr_media_stream_session_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_media_stream_session_modificable BEFORE INSERT OR DELETE OR UPDATE ON public.media_stream_session FOR EACH ROW EXECUTE FUNCTION public.fn_validar_media_stream_modificable();


--
-- Name: mensaje_chat tr_mensaje_chat_operacion_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_mensaje_chat_operacion_modificable BEFORE INSERT OR DELETE OR UPDATE ON public.mensaje_chat FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: novedad_operacion tr_novedad_operacion_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_novedad_operacion_modificable BEFORE INSERT OR UPDATE ON public.novedad_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: novedad_operacion tr_novedad_operacion_touch; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_novedad_operacion_touch BEFORE UPDATE ON public.novedad_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_touch_fecha_actualizacion();


--
-- Name: operacion_equipo tr_oe_operacion_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_oe_operacion_modificable BEFORE INSERT OR UPDATE ON public.operacion_equipo FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: operacion_equipo tr_oe_sync_estado_equipo; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_oe_sync_estado_equipo AFTER INSERT OR DELETE OR UPDATE ON public.operacion_equipo FOR EACH ROW EXECUTE FUNCTION public.fn_sync_estado_equipo_trigger();


--
-- Name: operacion tr_operacion_sync_chat_estado; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_operacion_sync_chat_estado AFTER UPDATE OF estado ON public.operacion FOR EACH ROW EXECUTE FUNCTION public.fn_sync_chat_operacion();


--
-- Name: operacion tr_operacion_sync_chat_insert; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_operacion_sync_chat_insert AFTER INSERT ON public.operacion FOR EACH ROW EXECUTE FUNCTION public.fn_sync_chat_operacion();


--
-- Name: operacion tr_operacion_touch; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_operacion_touch BEFORE UPDATE ON public.operacion FOR EACH ROW EXECUTE FUNCTION public.fn_touch_fecha_actualizacion();


--
-- Name: participante_chat tr_participante_chat_operacion_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_participante_chat_operacion_modificable BEFORE INSERT OR DELETE OR UPDATE ON public.participante_chat FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: personal_equipo tr_pe_sync_estado_equipo; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_pe_sync_estado_equipo AFTER INSERT OR DELETE OR UPDATE ON public.personal_equipo FOR EACH ROW EXECUTE FUNCTION public.fn_sync_estado_equipo_trigger();


--
-- Name: puntos_interes tr_poi_operacion_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_poi_operacion_modificable BEFORE INSERT OR UPDATE ON public.puntos_interes FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: puntos_interes tr_poi_touch; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_poi_touch BEFORE UPDATE ON public.puntos_interes FOR EACH ROW EXECUTE FUNCTION public.fn_touch_fecha_actualizacion();


--
-- Name: ruta_navegacion tr_ruta_nav_operacion_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_ruta_nav_operacion_modificable BEFORE INSERT OR UPDATE ON public.ruta_navegacion FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: ruta_operacion tr_ruta_operacion_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_ruta_operacion_modificable BEFORE INSERT OR UPDATE ON public.ruta_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: ruta_operacion tr_ruta_operacion_touch; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_ruta_operacion_touch BEFORE UPDATE ON public.ruta_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_touch_fecha_actualizacion();


--
-- Name: signos_vitales_personal tr_svp_estado_operacion_creacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_svp_estado_operacion_creacion BEFORE INSERT ON public.signos_vitales_personal FOR EACH ROW EXECUTE FUNCTION public.fn_set_estado_operacion_creacion_signos_vitales();


--
-- Name: signos_vitales_personal tr_svp_op_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_svp_op_modificable BEFORE INSERT OR UPDATE ON public.signos_vitales_personal FOR EACH ROW EXECUTE FUNCTION public.fn_validar_signos_vitales_operacion_modificable();


--
-- Name: tracking_dispositivo tr_tracking_dispositivo_op_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_tracking_dispositivo_op_modificable BEFORE INSERT OR UPDATE ON public.tracking_dispositivo FOR EACH ROW EXECUTE FUNCTION public.fn_validar_tracking_ext_modificable();


--
-- Name: tracking_equipo tr_tracking_equipo_op_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_tracking_equipo_op_modificable BEFORE INSERT OR UPDATE ON public.tracking_equipo FOR EACH ROW EXECUTE FUNCTION public.fn_validar_tracking_ext_modificable();


--
-- Name: tracking_personal tr_tracking_personal_op_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_tracking_personal_op_modificable BEFORE INSERT OR UPDATE ON public.tracking_personal FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: tracking_vehiculo tr_tracking_vehiculo_op_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_tracking_vehiculo_op_modificable BEFORE INSERT OR UPDATE ON public.tracking_vehiculo FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: uso_equipo_operacion tr_ueo_operacion_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_ueo_operacion_modificable BEFORE INSERT OR UPDATE ON public.uso_equipo_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: operacion tr_validar_cut_operacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_validar_cut_operacion BEFORE INSERT OR UPDATE ON public.operacion FOR EACH ROW EXECUTE FUNCTION public.fn_validar_cut_operacion();


--
-- Name: uso_equipo_operacion tr_validar_destino_uso_equipo_operacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_validar_destino_uso_equipo_operacion BEFORE INSERT OR UPDATE ON public.uso_equipo_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_validar_destino_uso_equipo_operacion();


--
-- Name: vehiculo_operacion tr_validar_destino_vehiculo_operacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_validar_destino_vehiculo_operacion BEFORE INSERT OR UPDATE ON public.vehiculo_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_validar_destino_vehiculo_operacion();


--
-- Name: operacion_equipo tr_validar_disponibilidad_equipo; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_validar_disponibilidad_equipo BEFORE INSERT OR UPDATE ON public.operacion_equipo FOR EACH ROW EXECUTE FUNCTION public.fn_validar_disponibilidad_equipo();


--
-- Name: asignacion_operacion_personal tr_validar_disponibilidad_personal; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_validar_disponibilidad_personal BEFORE INSERT OR UPDATE ON public.asignacion_operacion_personal FOR EACH ROW EXECUTE FUNCTION public.fn_validar_disponibilidad_personal();


--
-- Name: uso_equipo_operacion tr_validar_disponibilidad_uso_equipo; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_validar_disponibilidad_uso_equipo BEFORE INSERT OR UPDATE ON public.uso_equipo_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_validar_disponibilidad_equipo();


--
-- Name: vehiculo_operacion tr_validar_disponibilidad_vehiculo; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_validar_disponibilidad_vehiculo BEFORE INSERT OR UPDATE ON public.vehiculo_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_validar_disponibilidad_vehiculo();


--
-- Name: area_interes tr_validar_geometria_area; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_validar_geometria_area BEFORE INSERT OR UPDATE ON public.area_interes FOR EACH ROW EXECUTE FUNCTION public.fn_validar_geometria_area();


--
-- Name: ruta_operacion tr_validar_geometria_ruta; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_validar_geometria_ruta BEFORE INSERT OR UPDATE ON public.ruta_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_validar_geometria_ruta();


--
-- Name: mando_operacion tr_validar_mando_operacion; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_validar_mando_operacion BEFORE INSERT OR UPDATE ON public.mando_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_validar_mando_operacion();


--
-- Name: grupo_equipo tr_validar_stock_equipo_grupo; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_validar_stock_equipo_grupo BEFORE INSERT OR UPDATE ON public.grupo_equipo FOR EACH ROW EXECUTE FUNCTION public.fn_validar_stock_equipo_grupo();


--
-- Name: vehiculo_operacion tr_vo_operacion_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_vo_operacion_modificable BEFORE INSERT OR UPDATE ON public.vehiculo_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: vehiculo_operacion tr_vo_sync_estado_vehiculo; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_vo_sync_estado_vehiculo AFTER INSERT OR DELETE OR UPDATE ON public.vehiculo_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_sync_estado_vehiculo_trigger();


--
-- Name: zona_operacion tr_zona_operacion_modificable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_zona_operacion_modificable BEFORE INSERT OR UPDATE ON public.zona_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_validar_operacion_modificable();


--
-- Name: zona_operacion tr_zona_operacion_touch; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER tr_zona_operacion_touch BEFORE UPDATE ON public.zona_operacion FOR EACH ROW EXECUTE FUNCTION public.fn_touch_fecha_actualizacion();


--
-- Name: area_interes area_interes_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.area_interes
    ADD CONSTRAINT area_interes_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: area_interes area_interes_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.area_interes
    ADD CONSTRAINT area_interes_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE CASCADE;


--
-- Name: area_interes area_interes_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.area_interes
    ADD CONSTRAINT area_interes_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario) ON DELETE CASCADE;


--
-- Name: asignacion_operacion_personal asignacion_operacion_personal_asignado_por_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.asignacion_operacion_personal
    ADD CONSTRAINT asignacion_operacion_personal_asignado_por_fkey FOREIGN KEY (asignado_por) REFERENCES public.usuario(id_usuario) ON DELETE RESTRICT;


--
-- Name: asignacion_operacion_personal asignacion_operacion_personal_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.asignacion_operacion_personal
    ADD CONSTRAINT asignacion_operacion_personal_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: asignacion_operacion_personal asignacion_operacion_personal_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.asignacion_operacion_personal
    ADD CONSTRAINT asignacion_operacion_personal_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE CASCADE;


--
-- Name: aviso_operacion aviso_operacion_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.aviso_operacion
    ADD CONSTRAINT aviso_operacion_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: aviso_operacion aviso_operacion_id_personal_emisor_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.aviso_operacion
    ADD CONSTRAINT aviso_operacion_id_personal_emisor_fkey FOREIGN KEY (id_personal_emisor) REFERENCES public.personal(id_personal) ON DELETE CASCADE;


--
-- Name: aviso_operacion aviso_operacion_id_personal_receptor_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.aviso_operacion
    ADD CONSTRAINT aviso_operacion_id_personal_receptor_fkey FOREIGN KEY (id_personal_receptor) REFERENCES public.personal(id_personal) ON DELETE SET NULL;


--
-- Name: aviso_operacion aviso_operacion_id_usuario_receptor_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.aviso_operacion
    ADD CONSTRAINT aviso_operacion_id_usuario_receptor_fkey FOREIGN KEY (id_usuario_receptor) REFERENCES public.usuario(id_usuario) ON DELETE SET NULL;


--
-- Name: chat_operacion chat_operacion_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.chat_operacion
    ADD CONSTRAINT chat_operacion_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: dibujo_libre_operacion dibujo_libre_operacion_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.dibujo_libre_operacion
    ADD CONSTRAINT dibujo_libre_operacion_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: dibujo_libre_operacion dibujo_libre_operacion_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.dibujo_libre_operacion
    ADD CONSTRAINT dibujo_libre_operacion_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE CASCADE;


--
-- Name: dibujo_libre_operacion dibujo_libre_operacion_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.dibujo_libre_operacion
    ADD CONSTRAINT dibujo_libre_operacion_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario) ON DELETE CASCADE;


--
-- Name: equipo_comunicacion equipo_comunicacion_id_equipo_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.equipo_comunicacion
    ADD CONSTRAINT equipo_comunicacion_id_equipo_fkey FOREIGN KEY (id_equipo) REFERENCES public.equipo(id_equipo) ON DELETE CASCADE;


--
-- Name: equipo_tactico equipo_tactico_id_equipo_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.equipo_tactico
    ADD CONSTRAINT equipo_tactico_id_equipo_fkey FOREIGN KEY (id_equipo) REFERENCES public.equipo(id_equipo) ON DELETE CASCADE;


--
-- Name: grupo_equipo fk_grupo_equipo_a_operacion_equipo; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_equipo
    ADD CONSTRAINT fk_grupo_equipo_a_operacion_equipo FOREIGN KEY (id_operacion, id_equipo) REFERENCES public.operacion_equipo(id_operacion, id_equipo) ON DELETE CASCADE;


--
-- Name: grupo_operacion fk_grupo_padre_misma_operacion; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_operacion
    ADD CONSTRAINT fk_grupo_padre_misma_operacion FOREIGN KEY (id_operacion, id_grupo_padre) REFERENCES public.grupo_operacion(id_operacion, id_grupo_operacion) ON DELETE CASCADE;


--
-- Name: grupo_vehiculo fk_grupo_vehiculo_a_vehiculo_operacion; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_vehiculo
    ADD CONSTRAINT fk_grupo_vehiculo_a_vehiculo_operacion FOREIGN KEY (id_operacion, id_vehiculo, id_personal) REFERENCES public.vehiculo_operacion(id_operacion, id_vehiculo, id_personal) ON DELETE CASCADE;


--
-- Name: grupo_vehiculo fk_grupo_vehiculo_personal_en_grupo; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_vehiculo
    ADD CONSTRAINT fk_grupo_vehiculo_personal_en_grupo FOREIGN KEY (id_grupo_operacion, id_personal) REFERENCES public.grupo_personal(id_grupo_operacion, id_personal) ON DELETE CASCADE;


--
-- Name: mando_operacion fk_mando_cell_en_operacion; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.mando_operacion
    ADD CONSTRAINT fk_mando_cell_en_operacion FOREIGN KEY (id_operacion, id_cell) REFERENCES public.asignacion_operacion_personal(id_operacion, id_personal) ON DELETE CASCADE;


--
-- Name: mando_operacion fk_mando_cet_en_operacion; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.mando_operacion
    ADD CONSTRAINT fk_mando_cet_en_operacion FOREIGN KEY (id_operacion, id_cet) REFERENCES public.asignacion_operacion_personal(id_operacion, id_personal) ON DELETE CASCADE;


--
-- Name: signos_vitales_personal fk_svp_asignacion; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.signos_vitales_personal
    ADD CONSTRAINT fk_svp_asignacion FOREIGN KEY (id_operacion, id_personal) REFERENCES public.asignacion_operacion_personal(id_operacion, id_personal) ON DELETE CASCADE;


--
-- Name: uso_equipo_operacion fk_uso_equipo_operacion_a_operacion_equipo; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.uso_equipo_operacion
    ADD CONSTRAINT fk_uso_equipo_operacion_a_operacion_equipo FOREIGN KEY (id_operacion, id_equipo) REFERENCES public.operacion_equipo(id_operacion, id_equipo) ON DELETE CASCADE;


--
-- Name: geo_mensaje geo_mensaje_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.geo_mensaje
    ADD CONSTRAINT geo_mensaje_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: grupo_equipo grupo_equipo_asignado_por_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_equipo
    ADD CONSTRAINT grupo_equipo_asignado_por_fkey FOREIGN KEY (asignado_por) REFERENCES public.usuario(id_usuario) ON DELETE RESTRICT;


--
-- Name: grupo_equipo grupo_equipo_id_equipo_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_equipo
    ADD CONSTRAINT grupo_equipo_id_equipo_fkey FOREIGN KEY (id_equipo) REFERENCES public.equipo(id_equipo) ON DELETE RESTRICT;


--
-- Name: grupo_equipo grupo_equipo_id_grupo_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_equipo
    ADD CONSTRAINT grupo_equipo_id_grupo_operacion_fkey FOREIGN KEY (id_grupo_operacion) REFERENCES public.grupo_operacion(id_grupo_operacion) ON DELETE CASCADE;


--
-- Name: grupo_equipo grupo_equipo_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_equipo
    ADD CONSTRAINT grupo_equipo_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: grupo_operacion grupo_operacion_creado_por_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_operacion
    ADD CONSTRAINT grupo_operacion_creado_por_fkey FOREIGN KEY (creado_por) REFERENCES public.usuario(id_usuario) ON DELETE RESTRICT;


--
-- Name: grupo_operacion grupo_operacion_id_grupo_padre_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_operacion
    ADD CONSTRAINT grupo_operacion_id_grupo_padre_fkey FOREIGN KEY (id_grupo_padre) REFERENCES public.grupo_operacion(id_grupo_operacion) ON DELETE CASCADE;


--
-- Name: grupo_operacion grupo_operacion_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_operacion
    ADD CONSTRAINT grupo_operacion_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: grupo_personal grupo_personal_asignado_por_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_personal
    ADD CONSTRAINT grupo_personal_asignado_por_fkey FOREIGN KEY (asignado_por) REFERENCES public.usuario(id_usuario) ON DELETE RESTRICT;


--
-- Name: grupo_personal grupo_personal_id_grupo_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_personal
    ADD CONSTRAINT grupo_personal_id_grupo_operacion_fkey FOREIGN KEY (id_grupo_operacion) REFERENCES public.grupo_operacion(id_grupo_operacion) ON DELETE CASCADE;


--
-- Name: grupo_personal grupo_personal_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_personal
    ADD CONSTRAINT grupo_personal_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE CASCADE;


--
-- Name: grupo_vehiculo grupo_vehiculo_asignado_por_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_vehiculo
    ADD CONSTRAINT grupo_vehiculo_asignado_por_fkey FOREIGN KEY (asignado_por) REFERENCES public.usuario(id_usuario) ON DELETE RESTRICT;


--
-- Name: grupo_vehiculo grupo_vehiculo_id_grupo_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_vehiculo
    ADD CONSTRAINT grupo_vehiculo_id_grupo_operacion_fkey FOREIGN KEY (id_grupo_operacion) REFERENCES public.grupo_operacion(id_grupo_operacion) ON DELETE CASCADE;


--
-- Name: grupo_vehiculo grupo_vehiculo_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_vehiculo
    ADD CONSTRAINT grupo_vehiculo_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: grupo_vehiculo grupo_vehiculo_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_vehiculo
    ADD CONSTRAINT grupo_vehiculo_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE CASCADE;


--
-- Name: grupo_vehiculo grupo_vehiculo_id_vehiculo_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grupo_vehiculo
    ADD CONSTRAINT grupo_vehiculo_id_vehiculo_fkey FOREIGN KEY (id_vehiculo) REFERENCES public.vehiculo(id_vehiculo) ON DELETE RESTRICT;


--
-- Name: mando_operacion mando_operacion_asignado_por_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.mando_operacion
    ADD CONSTRAINT mando_operacion_asignado_por_fkey FOREIGN KEY (asignado_por) REFERENCES public.usuario(id_usuario) ON DELETE RESTRICT;


--
-- Name: mando_operacion mando_operacion_id_cell_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.mando_operacion
    ADD CONSTRAINT mando_operacion_id_cell_fkey FOREIGN KEY (id_cell) REFERENCES public.personal(id_personal) ON DELETE CASCADE;


--
-- Name: mando_operacion mando_operacion_id_cet_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.mando_operacion
    ADD CONSTRAINT mando_operacion_id_cet_fkey FOREIGN KEY (id_cet) REFERENCES public.personal(id_personal) ON DELETE CASCADE;


--
-- Name: mando_operacion mando_operacion_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.mando_operacion
    ADD CONSTRAINT mando_operacion_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: marca_edificio marca_edificio_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.marca_edificio
    ADD CONSTRAINT marca_edificio_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: marca_edificio marca_edificio_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.marca_edificio
    ADD CONSTRAINT marca_edificio_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE CASCADE;


--
-- Name: marca_edificio marca_edificio_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.marca_edificio
    ADD CONSTRAINT marca_edificio_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario) ON DELETE CASCADE;


--
-- Name: media_stream_recording media_stream_recording_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.media_stream_recording
    ADD CONSTRAINT media_stream_recording_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: media_stream_recording media_stream_recording_id_stream_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.media_stream_recording
    ADD CONSTRAINT media_stream_recording_id_stream_fkey FOREIGN KEY (id_stream) REFERENCES public.media_stream_session(id_stream) ON DELETE CASCADE;


--
-- Name: media_stream_session media_stream_session_id_dispositivo_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.media_stream_session
    ADD CONSTRAINT media_stream_session_id_dispositivo_fkey FOREIGN KEY (id_dispositivo) REFERENCES public.dispositivo(id_dispositivo) ON DELETE SET NULL;


--
-- Name: media_stream_session media_stream_session_id_equipo_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.media_stream_session
    ADD CONSTRAINT media_stream_session_id_equipo_fkey FOREIGN KEY (id_equipo) REFERENCES public.equipo(id_equipo) ON DELETE SET NULL;


--
-- Name: media_stream_session media_stream_session_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.media_stream_session
    ADD CONSTRAINT media_stream_session_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: media_stream_session media_stream_session_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.media_stream_session
    ADD CONSTRAINT media_stream_session_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE SET NULL;


--
-- Name: media_stream_session media_stream_session_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.media_stream_session
    ADD CONSTRAINT media_stream_session_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario) ON DELETE SET NULL;


--
-- Name: mensaje_chat mensaje_chat_id_chat_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.mensaje_chat
    ADD CONSTRAINT mensaje_chat_id_chat_fkey FOREIGN KEY (id_chat) REFERENCES public.chat_operacion(id_chat) ON DELETE CASCADE;


--
-- Name: mensaje_chat mensaje_chat_id_participante_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.mensaje_chat
    ADD CONSTRAINT mensaje_chat_id_participante_fkey FOREIGN KEY (id_participante) REFERENCES public.participante_chat(id_participante) ON DELETE CASCADE;


--
-- Name: novedad_operacion novedad_operacion_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.novedad_operacion
    ADD CONSTRAINT novedad_operacion_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: novedad_operacion novedad_operacion_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.novedad_operacion
    ADD CONSTRAINT novedad_operacion_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE SET NULL;


--
-- Name: novedad_operacion novedad_operacion_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.novedad_operacion
    ADD CONSTRAINT novedad_operacion_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario) ON DELETE SET NULL;


--
-- Name: operacion operacion_creada_por_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion
    ADD CONSTRAINT operacion_creada_por_fkey FOREIGN KEY (creada_por) REFERENCES public.usuario(id_usuario) ON DELETE RESTRICT;


--
-- Name: operacion_cuadricula operacion_cuadricula_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_cuadricula
    ADD CONSTRAINT operacion_cuadricula_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: operacion_cuadricula operacion_cuadricula_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_cuadricula
    ADD CONSTRAINT operacion_cuadricula_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE SET NULL;


--
-- Name: operacion_cuadricula operacion_cuadricula_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_cuadricula
    ADD CONSTRAINT operacion_cuadricula_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario) ON DELETE SET NULL;


--
-- Name: operacion_dispositivo operacion_dispositivo_asignado_por_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_dispositivo
    ADD CONSTRAINT operacion_dispositivo_asignado_por_fkey FOREIGN KEY (asignado_por) REFERENCES public.usuario(id_usuario) ON DELETE RESTRICT;


--
-- Name: operacion_dispositivo operacion_dispositivo_id_dispositivo_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_dispositivo
    ADD CONSTRAINT operacion_dispositivo_id_dispositivo_fkey FOREIGN KEY (id_dispositivo) REFERENCES public.dispositivo(id_dispositivo) ON DELETE RESTRICT;


--
-- Name: operacion_dispositivo operacion_dispositivo_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_dispositivo
    ADD CONSTRAINT operacion_dispositivo_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: operacion_dispositivo operacion_dispositivo_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_dispositivo
    ADD CONSTRAINT operacion_dispositivo_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE CASCADE;


--
-- Name: operacion_equipo operacion_equipo_asignado_por_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_equipo
    ADD CONSTRAINT operacion_equipo_asignado_por_fkey FOREIGN KEY (asignado_por) REFERENCES public.usuario(id_usuario) ON DELETE RESTRICT;


--
-- Name: operacion_equipo operacion_equipo_id_equipo_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_equipo
    ADD CONSTRAINT operacion_equipo_id_equipo_fkey FOREIGN KEY (id_equipo) REFERENCES public.equipo(id_equipo) ON DELETE RESTRICT;


--
-- Name: operacion_equipo operacion_equipo_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_equipo
    ADD CONSTRAINT operacion_equipo_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: operacion_equipo operacion_equipo_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_equipo
    ADD CONSTRAINT operacion_equipo_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE SET NULL;


--
-- Name: operacion_equipo operacion_equipo_id_vehiculo_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_equipo
    ADD CONSTRAINT operacion_equipo_id_vehiculo_fkey FOREIGN KEY (id_vehiculo) REFERENCES public.vehiculo(id_vehiculo) ON DELETE SET NULL;


--
-- Name: operacion_evento operacion_evento_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_evento
    ADD CONSTRAINT operacion_evento_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: operacion_evento operacion_evento_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_evento
    ADD CONSTRAINT operacion_evento_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE SET NULL;


--
-- Name: operacion_evento operacion_evento_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion_evento
    ADD CONSTRAINT operacion_evento_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario) ON DELETE SET NULL;


--
-- Name: operacion operacion_id_cut_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.operacion
    ADD CONSTRAINT operacion_id_cut_fkey FOREIGN KEY (id_cut) REFERENCES public.personal(id_personal) ON DELETE RESTRICT;


--
-- Name: participante_chat participante_chat_id_chat_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.participante_chat
    ADD CONSTRAINT participante_chat_id_chat_fkey FOREIGN KEY (id_chat) REFERENCES public.chat_operacion(id_chat) ON DELETE CASCADE;


--
-- Name: participante_chat participante_chat_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.participante_chat
    ADD CONSTRAINT participante_chat_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE CASCADE;


--
-- Name: participante_chat participante_chat_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.participante_chat
    ADD CONSTRAINT participante_chat_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario) ON DELETE CASCADE;


--
-- Name: personal personal_creado_por_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal
    ADD CONSTRAINT personal_creado_por_fkey FOREIGN KEY (creado_por) REFERENCES public.usuario(id_usuario) ON DELETE RESTRICT;


--
-- Name: personal_equipo personal_equipo_asignado_por_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_equipo
    ADD CONSTRAINT personal_equipo_asignado_por_fkey FOREIGN KEY (asignado_por) REFERENCES public.usuario(id_usuario) ON DELETE RESTRICT;


--
-- Name: personal_equipo personal_equipo_id_equipo_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_equipo
    ADD CONSTRAINT personal_equipo_id_equipo_fkey FOREIGN KEY (id_equipo) REFERENCES public.equipo(id_equipo) ON DELETE RESTRICT;


--
-- Name: personal_equipo personal_equipo_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.personal_equipo
    ADD CONSTRAINT personal_equipo_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE CASCADE;


--
-- Name: ptt_asignacion ptt_asignacion_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ptt_asignacion
    ADD CONSTRAINT ptt_asignacion_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE CASCADE;


--
-- Name: puntos_interes puntos_interes_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.puntos_interes
    ADD CONSTRAINT puntos_interes_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: puntos_interes puntos_interes_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.puntos_interes
    ADD CONSTRAINT puntos_interes_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE CASCADE;


--
-- Name: puntos_interes puntos_interes_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.puntos_interes
    ADD CONSTRAINT puntos_interes_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario) ON DELETE CASCADE;


--
-- Name: ruta_navegacion ruta_navegacion_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ruta_navegacion
    ADD CONSTRAINT ruta_navegacion_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: ruta_navegacion ruta_navegacion_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ruta_navegacion
    ADD CONSTRAINT ruta_navegacion_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE SET NULL;


--
-- Name: ruta_navegacion ruta_navegacion_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ruta_navegacion
    ADD CONSTRAINT ruta_navegacion_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario) ON DELETE SET NULL;


--
-- Name: ruta_navegacion ruta_navegacion_id_vehiculo_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ruta_navegacion
    ADD CONSTRAINT ruta_navegacion_id_vehiculo_fkey FOREIGN KEY (id_vehiculo) REFERENCES public.vehiculo(id_vehiculo) ON DELETE SET NULL;


--
-- Name: ruta_operacion ruta_operacion_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ruta_operacion
    ADD CONSTRAINT ruta_operacion_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: ruta_operacion ruta_operacion_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ruta_operacion
    ADD CONSTRAINT ruta_operacion_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE CASCADE;


--
-- Name: ruta_operacion ruta_operacion_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ruta_operacion
    ADD CONSTRAINT ruta_operacion_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario) ON DELETE CASCADE;


--
-- Name: signos_vitales_personal signos_vitales_personal_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.signos_vitales_personal
    ADD CONSTRAINT signos_vitales_personal_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: signos_vitales_personal signos_vitales_personal_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.signos_vitales_personal
    ADD CONSTRAINT signos_vitales_personal_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE CASCADE;


--
-- Name: tracking_dispositivo tracking_dispositivo_id_dispositivo_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tracking_dispositivo
    ADD CONSTRAINT tracking_dispositivo_id_dispositivo_fkey FOREIGN KEY (id_dispositivo) REFERENCES public.dispositivo(id_dispositivo) ON DELETE CASCADE;


--
-- Name: tracking_dispositivo tracking_dispositivo_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tracking_dispositivo
    ADD CONSTRAINT tracking_dispositivo_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: tracking_equipo tracking_equipo_id_equipo_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tracking_equipo
    ADD CONSTRAINT tracking_equipo_id_equipo_fkey FOREIGN KEY (id_equipo) REFERENCES public.equipo(id_equipo) ON DELETE CASCADE;


--
-- Name: tracking_equipo tracking_equipo_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tracking_equipo
    ADD CONSTRAINT tracking_equipo_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: tracking_personal tracking_personal_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tracking_personal
    ADD CONSTRAINT tracking_personal_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: tracking_personal tracking_personal_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tracking_personal
    ADD CONSTRAINT tracking_personal_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE CASCADE;


--
-- Name: tracking_vehiculo tracking_vehiculo_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tracking_vehiculo
    ADD CONSTRAINT tracking_vehiculo_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: tracking_vehiculo tracking_vehiculo_id_vehiculo_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tracking_vehiculo
    ADD CONSTRAINT tracking_vehiculo_id_vehiculo_fkey FOREIGN KEY (id_vehiculo) REFERENCES public.vehiculo(id_vehiculo) ON DELETE CASCADE;


--
-- Name: uso_equipo_operacion uso_equipo_operacion_asignado_por_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.uso_equipo_operacion
    ADD CONSTRAINT uso_equipo_operacion_asignado_por_fkey FOREIGN KEY (asignado_por) REFERENCES public.usuario(id_usuario) ON DELETE RESTRICT;


--
-- Name: uso_equipo_operacion uso_equipo_operacion_id_equipo_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.uso_equipo_operacion
    ADD CONSTRAINT uso_equipo_operacion_id_equipo_fkey FOREIGN KEY (id_equipo) REFERENCES public.equipo(id_equipo) ON DELETE RESTRICT;


--
-- Name: uso_equipo_operacion uso_equipo_operacion_id_grupo_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.uso_equipo_operacion
    ADD CONSTRAINT uso_equipo_operacion_id_grupo_operacion_fkey FOREIGN KEY (id_grupo_operacion) REFERENCES public.grupo_operacion(id_grupo_operacion) ON DELETE SET NULL;


--
-- Name: uso_equipo_operacion uso_equipo_operacion_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.uso_equipo_operacion
    ADD CONSTRAINT uso_equipo_operacion_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: uso_equipo_operacion uso_equipo_operacion_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.uso_equipo_operacion
    ADD CONSTRAINT uso_equipo_operacion_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE CASCADE;


--
-- Name: uso_equipo_operacion uso_equipo_operacion_id_vehiculo_contexto_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.uso_equipo_operacion
    ADD CONSTRAINT uso_equipo_operacion_id_vehiculo_contexto_fkey FOREIGN KEY (id_vehiculo_contexto) REFERENCES public.vehiculo(id_vehiculo) ON DELETE SET NULL;


--
-- Name: vehiculo_equipo vehiculo_equipo_id_equipo_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehiculo_equipo
    ADD CONSTRAINT vehiculo_equipo_id_equipo_fkey FOREIGN KEY (id_equipo) REFERENCES public.equipo(id_equipo) ON DELETE RESTRICT;


--
-- Name: vehiculo_equipo vehiculo_equipo_id_vehiculo_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehiculo_equipo
    ADD CONSTRAINT vehiculo_equipo_id_vehiculo_fkey FOREIGN KEY (id_vehiculo) REFERENCES public.vehiculo(id_vehiculo) ON DELETE CASCADE;


--
-- Name: vehiculo_operacion vehiculo_operacion_asignado_por_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehiculo_operacion
    ADD CONSTRAINT vehiculo_operacion_asignado_por_fkey FOREIGN KEY (asignado_por) REFERENCES public.usuario(id_usuario) ON DELETE RESTRICT;


--
-- Name: vehiculo_operacion vehiculo_operacion_id_grupo_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehiculo_operacion
    ADD CONSTRAINT vehiculo_operacion_id_grupo_operacion_fkey FOREIGN KEY (id_grupo_operacion) REFERENCES public.grupo_operacion(id_grupo_operacion) ON DELETE SET NULL;


--
-- Name: vehiculo_operacion vehiculo_operacion_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehiculo_operacion
    ADD CONSTRAINT vehiculo_operacion_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- Name: vehiculo_operacion vehiculo_operacion_id_personal_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehiculo_operacion
    ADD CONSTRAINT vehiculo_operacion_id_personal_fkey FOREIGN KEY (id_personal) REFERENCES public.personal(id_personal) ON DELETE CASCADE;


--
-- Name: vehiculo_operacion vehiculo_operacion_id_vehiculo_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehiculo_operacion
    ADD CONSTRAINT vehiculo_operacion_id_vehiculo_fkey FOREIGN KEY (id_vehiculo) REFERENCES public.vehiculo(id_vehiculo) ON DELETE RESTRICT;


--
-- Name: zona_operacion zona_operacion_creado_por_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.zona_operacion
    ADD CONSTRAINT zona_operacion_creado_por_fkey FOREIGN KEY (creado_por) REFERENCES public.usuario(id_usuario);


--
-- Name: zona_operacion zona_operacion_id_operacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.zona_operacion
    ADD CONSTRAINT zona_operacion_id_operacion_fkey FOREIGN KEY (id_operacion) REFERENCES public.operacion(id_operacion) ON DELETE CASCADE;


--
-- PostgreSQL database dump complete
--

\unrestrict GJHRTgr7u2bRYNdK2QAMkiTbgz2DFkg5iHCNW6BnuAgGkfOrTRmE8XrEIg8PREE

