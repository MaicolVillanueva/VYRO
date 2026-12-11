--
-- PostgreSQL database dump
--


-- Dumped from database version 18.6
-- Dumped by pg_dump version 18.6

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: area; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.area (
    id_area integer NOT NULL,
    nombre character varying(100) NOT NULL,
    descripcion character varying(300),
    estado boolean DEFAULT true NOT NULL
);


--
-- Name: area_id_area_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.area_id_area_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: area_id_area_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.area_id_area_seq OWNED BY public.area.id_area;


--
-- Name: auditoria; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.auditoria (
    id_auditoria bigint NOT NULL,
    id_usuario integer,
    modulo character varying(50) NOT NULL,
    accion character varying(50) NOT NULL,
    tabla_afectada character varying(100),
    id_registro character varying(50),
    valor_anterior text,
    valor_nuevo text,
    fecha timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    ip_origen character varying(45)
);


--
-- Name: auditoria_id_auditoria_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.auditoria_id_auditoria_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: auditoria_id_auditoria_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.auditoria_id_auditoria_seq OWNED BY public.auditoria.id_auditoria;


--
-- Name: cliente; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.cliente (
    id_cliente integer NOT NULL,
    tipo_documento character varying(10) NOT NULL,
    numero_documento character varying(20) NOT NULL,
    nombre_razon_social character varying(150) NOT NULL,
    telefono character varying(20),
    correo character varying(150),
    direccion character varying(250),
    limite_credito numeric(18,2) DEFAULT 0 NOT NULL,
    dias_credito integer DEFAULT 0 NOT NULL,
    estado boolean DEFAULT true NOT NULL,
    fecha_registro timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT cliente_dias_credito_check CHECK ((dias_credito >= 0)),
    CONSTRAINT cliente_limite_credito_check CHECK ((limite_credito >= (0)::numeric))
);


--
-- Name: cliente_id_cliente_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.cliente ALTER COLUMN id_cliente ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.cliente_id_cliente_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: color; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.color (
    id_color integer NOT NULL,
    nombre character varying(50) NOT NULL,
    codigo_hex character varying(30),
    estado boolean DEFAULT true NOT NULL
);


--
-- Name: color_id_color_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.color ALTER COLUMN id_color ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.color_id_color_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: consumo_material_lote; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.consumo_material_lote (
    id_consumo bigint NOT NULL,
    id_lote integer NOT NULL,
    id_material integer NOT NULL,
    cantidad_planificada numeric(18,4) NOT NULL,
    cantidad_real numeric(18,4) NOT NULL,
    fecha_registro timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    observacion character varying(300)
);


--
-- Name: consumo_material_lote_id_consumo_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.consumo_material_lote_id_consumo_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: consumo_material_lote_id_consumo_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.consumo_material_lote_id_consumo_seq OWNED BY public.consumo_material_lote.id_consumo;


--
-- Name: control_calidad; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.control_calidad (
    id_control integer NOT NULL,
    id_lote integer NOT NULL,
    id_usuario integer NOT NULL,
    fecha timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    cantidad_revisada integer NOT NULL,
    cantidad_aprobada integer DEFAULT 0 NOT NULL,
    cantidad_reparable integer DEFAULT 0 NOT NULL,
    cantidad_defectuosa integer DEFAULT 0 NOT NULL,
    observacion character varying(500),
    CONSTRAINT control_calidad_cantidad_aprobada_check CHECK ((cantidad_aprobada >= 0)),
    CONSTRAINT control_calidad_cantidad_defectuosa_check CHECK ((cantidad_defectuosa >= 0)),
    CONSTRAINT control_calidad_cantidad_reparable_check CHECK ((cantidad_reparable >= 0)),
    CONSTRAINT control_calidad_cantidad_revisada_check CHECK ((cantidad_revisada > 0))
);


--
-- Name: control_calidad_id_control_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.control_calidad_id_control_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: control_calidad_id_control_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.control_calidad_id_control_seq OWNED BY public.control_calidad.id_control;


--
-- Name: detalle_defecto; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.detalle_defecto (
    id_detalle_defecto integer NOT NULL,
    id_control integer NOT NULL,
    id_tipo_defecto integer NOT NULL,
    cantidad integer NOT NULL,
    observacion character varying(300),
    CONSTRAINT detalle_defecto_cantidad_check CHECK ((cantidad > 0))
);


--
-- Name: detalle_defecto_id_detalle_defecto_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.detalle_defecto_id_detalle_defecto_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: detalle_defecto_id_detalle_defecto_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.detalle_defecto_id_detalle_defecto_seq OWNED BY public.detalle_defecto.id_detalle_defecto;


--
-- Name: detalle_devolucion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.detalle_devolucion (
    id_detalle_devolucion integer NOT NULL,
    id_devolucion integer NOT NULL,
    id_variante integer NOT NULL,
    id_variante_cambio integer,
    cantidad integer NOT NULL,
    precio_unitario numeric(18,2) DEFAULT 0 NOT NULL,
    condicion_producto character varying(30) DEFAULT 'BUEN_ESTADO'::character varying NOT NULL,
    reingreso_stock boolean DEFAULT true NOT NULL,
    observacion character varying(300),
    CONSTRAINT detalle_devolucion_cantidad_check CHECK ((cantidad > 0)),
    CONSTRAINT detalle_devolucion_precio_unitario_check CHECK ((precio_unitario >= (0)::numeric))
);


--
-- Name: detalle_devolucion_id_detalle_devolucion_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.detalle_devolucion_id_detalle_devolucion_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: detalle_devolucion_id_detalle_devolucion_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.detalle_devolucion_id_detalle_devolucion_seq OWNED BY public.detalle_devolucion.id_detalle_devolucion;


--
-- Name: detalle_ficha_tecnica; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.detalle_ficha_tecnica (
    id_detalle_ficha integer NOT NULL,
    id_ficha integer NOT NULL,
    id_material integer NOT NULL,
    cantidad_por_par numeric(18,4) NOT NULL,
    CONSTRAINT detalle_ficha_tecnica_cantidad_por_par_check CHECK ((cantidad_por_par > (0)::numeric))
);


--
-- Name: detalle_ficha_tecnica_id_detalle_ficha_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.detalle_ficha_tecnica_id_detalle_ficha_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: detalle_ficha_tecnica_id_detalle_ficha_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.detalle_ficha_tecnica_id_detalle_ficha_seq OWNED BY public.detalle_ficha_tecnica.id_detalle_ficha;


--
-- Name: detalle_orden_compra; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.detalle_orden_compra (
    id_detalle_compra integer NOT NULL,
    id_orden_compra integer NOT NULL,
    id_material integer NOT NULL,
    cantidad_solicitada numeric(18,4) NOT NULL,
    cantidad_recibida numeric(18,4) DEFAULT 0 NOT NULL,
    precio_unitario numeric(18,4) DEFAULT 0 NOT NULL,
    subtotal numeric(18,2) DEFAULT 0 NOT NULL,
    CONSTRAINT detalle_orden_compra_cantidad_recibida_check CHECK ((cantidad_recibida >= (0)::numeric)),
    CONSTRAINT detalle_orden_compra_cantidad_solicitada_check CHECK ((cantidad_solicitada > (0)::numeric)),
    CONSTRAINT detalle_orden_compra_precio_unitario_check CHECK ((precio_unitario >= (0)::numeric))
);


--
-- Name: detalle_orden_compra_id_detalle_compra_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.detalle_orden_compra_id_detalle_compra_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: detalle_orden_compra_id_detalle_compra_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.detalle_orden_compra_id_detalle_compra_seq OWNED BY public.detalle_orden_compra.id_detalle_compra;


--
-- Name: detalle_orden_produccion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.detalle_orden_produccion (
    id_detalle_op integer NOT NULL,
    id_orden_produccion integer NOT NULL,
    id_variante integer NOT NULL,
    id_ficha integer NOT NULL,
    cantidad_solicitada integer NOT NULL,
    cantidad_producida integer DEFAULT 0 NOT NULL,
    cantidad_pendiente integer NOT NULL,
    estado character varying(30) DEFAULT 'PENDIENTE'::character varying NOT NULL,
    CONSTRAINT detalle_orden_produccion_cantidad_pendiente_check CHECK ((cantidad_pendiente >= 0)),
    CONSTRAINT detalle_orden_produccion_cantidad_producida_check CHECK ((cantidad_producida >= 0)),
    CONSTRAINT detalle_orden_produccion_cantidad_solicitada_check CHECK ((cantidad_solicitada > 0))
);


--
-- Name: detalle_orden_produccion_id_detalle_op_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.detalle_orden_produccion_id_detalle_op_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: detalle_orden_produccion_id_detalle_op_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.detalle_orden_produccion_id_detalle_op_seq OWNED BY public.detalle_orden_produccion.id_detalle_op;


--
-- Name: detalle_pedido; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.detalle_pedido (
    id_detalle_pedido integer NOT NULL,
    id_pedido integer NOT NULL,
    id_variante integer NOT NULL,
    cantidad integer NOT NULL,
    precio_unitario numeric(18,2) NOT NULL,
    subtotal numeric(18,2) NOT NULL,
    CONSTRAINT detalle_pedido_cantidad_check CHECK ((cantidad > 0)),
    CONSTRAINT detalle_pedido_precio_unitario_check CHECK ((precio_unitario >= (0)::numeric)),
    CONSTRAINT detalle_pedido_subtotal_check CHECK ((subtotal >= (0)::numeric))
);


--
-- Name: detalle_pedido_id_detalle_pedido_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.detalle_pedido ALTER COLUMN id_detalle_pedido ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.detalle_pedido_id_detalle_pedido_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: detalle_recepcion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.detalle_recepcion (
    id_detalle_recepcion integer NOT NULL,
    id_recepcion integer NOT NULL,
    id_detalle_compra integer NOT NULL,
    cantidad_recibida numeric(18,4) NOT NULL,
    CONSTRAINT detalle_recepcion_cantidad_recibida_check CHECK ((cantidad_recibida > (0)::numeric))
);


--
-- Name: detalle_recepcion_id_detalle_recepcion_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.detalle_recepcion_id_detalle_recepcion_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: detalle_recepcion_id_detalle_recepcion_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.detalle_recepcion_id_detalle_recepcion_seq OWNED BY public.detalle_recepcion.id_detalle_recepcion;


--
-- Name: detalle_venta; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.detalle_venta (
    id_detalle_venta integer NOT NULL,
    id_venta integer NOT NULL,
    id_variante integer NOT NULL,
    cantidad integer NOT NULL,
    precio_unitario numeric(18,2) NOT NULL,
    subtotal numeric(18,2) NOT NULL,
    CONSTRAINT detalle_venta_cantidad_check CHECK ((cantidad > 0)),
    CONSTRAINT detalle_venta_precio_unitario_check CHECK ((precio_unitario >= (0)::numeric)),
    CONSTRAINT detalle_venta_subtotal_check CHECK ((subtotal >= (0)::numeric))
);


--
-- Name: detalle_venta_id_detalle_venta_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.detalle_venta ALTER COLUMN id_detalle_venta ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.detalle_venta_id_detalle_venta_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: devolucion_cliente; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.devolucion_cliente (
    id_devolucion integer NOT NULL,
    id_venta integer NOT NULL,
    id_usuario integer NOT NULL,
    codigo character varying(30) NOT NULL,
    tipo_operacion character varying(20) DEFAULT 'DEVOLUCION'::character varying NOT NULL,
    fecha timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    motivo character varying(300) NOT NULL,
    observacion character varying(500),
    monto_devuelto numeric(18,2) DEFAULT 0 NOT NULL,
    estado character varying(20) DEFAULT 'REGISTRADA'::character varying NOT NULL,
    CONSTRAINT devolucion_cliente_monto_devuelto_check CHECK ((monto_devuelto >= (0)::numeric))
);


--
-- Name: devolucion_cliente_id_devolucion_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.devolucion_cliente_id_devolucion_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: devolucion_cliente_id_devolucion_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.devolucion_cliente_id_devolucion_seq OWNED BY public.devolucion_cliente.id_devolucion;


--
-- Name: etapa_produccion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.etapa_produccion (
    id_etapa integer NOT NULL,
    nombre character varying(50) NOT NULL,
    orden integer NOT NULL,
    estado boolean DEFAULT true NOT NULL
);


--
-- Name: etapa_produccion_id_etapa_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.etapa_produccion_id_etapa_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: etapa_produccion_id_etapa_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.etapa_produccion_id_etapa_seq OWNED BY public.etapa_produccion.id_etapa;


--
-- Name: ficha_tecnica; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.ficha_tecnica (
    id_ficha integer NOT NULL,
    id_modelo integer NOT NULL,
    version integer DEFAULT 1 NOT NULL,
    fecha_creacion timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    estado boolean DEFAULT true NOT NULL,
    observacion character varying(500)
);


--
-- Name: ficha_tecnica_id_ficha_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.ficha_tecnica_id_ficha_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: ficha_tecnica_id_ficha_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.ficha_tecnica_id_ficha_seq OWNED BY public.ficha_tecnica.id_ficha;


--
-- Name: inventario_material; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.inventario_material (
    id_inventario_material integer NOT NULL,
    id_material integer NOT NULL,
    stock_actual numeric(18,4) DEFAULT 0 NOT NULL,
    stock_minimo numeric(18,4) DEFAULT 0 NOT NULL,
    fecha_actualizacion timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT inventario_material_stock_actual_check CHECK ((stock_actual >= (0)::numeric)),
    CONSTRAINT inventario_material_stock_minimo_check CHECK ((stock_minimo >= (0)::numeric))
);


--
-- Name: inventario_material_id_inventario_material_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.inventario_material_id_inventario_material_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: inventario_material_id_inventario_material_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.inventario_material_id_inventario_material_seq OWNED BY public.inventario_material.id_inventario_material;


--
-- Name: inventario_producto; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.inventario_producto (
    id_inventario_producto integer NOT NULL,
    id_variante integer NOT NULL,
    stock_actual integer DEFAULT 0 NOT NULL,
    stock_minimo integer DEFAULT 0 NOT NULL,
    fecha_actualizacion timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT inventario_producto_stock_actual_check CHECK ((stock_actual >= 0)),
    CONSTRAINT inventario_producto_stock_minimo_check CHECK ((stock_minimo >= 0))
);


--
-- Name: inventario_producto_id_inventario_producto_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.inventario_producto ALTER COLUMN id_inventario_producto ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.inventario_producto_id_inventario_producto_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: liquidacion_trabajador; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.liquidacion_trabajador (
    id_liquidacion integer NOT NULL,
    id_trabajador integer NOT NULL,
    fecha_inicio date NOT NULL,
    fecha_fin date NOT NULL,
    monto_bruto numeric(18,2) DEFAULT 0 NOT NULL,
    monto_adelantos numeric(18,2) DEFAULT 0 NOT NULL,
    monto_descuentos numeric(18,2) DEFAULT 0 NOT NULL,
    monto_neto numeric(18,2) DEFAULT 0 NOT NULL,
    estado character varying(20) DEFAULT 'PENDIENTE'::character varying NOT NULL,
    fecha_generacion timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: liquidacion_trabajador_id_liquidacion_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.liquidacion_trabajador_id_liquidacion_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: liquidacion_trabajador_id_liquidacion_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.liquidacion_trabajador_id_liquidacion_seq OWNED BY public.liquidacion_trabajador.id_liquidacion;


--
-- Name: lote_etapa; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.lote_etapa (
    id_lote_etapa bigint NOT NULL,
    id_lote integer NOT NULL,
    id_etapa integer NOT NULL,
    id_usuario integer NOT NULL,
    fecha_inicio timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    fecha_fin timestamp without time zone,
    estado character varying(20) DEFAULT 'EN_PROCESO'::character varying NOT NULL,
    observacion character varying(500)
);


--
-- Name: lote_etapa_id_lote_etapa_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.lote_etapa_id_lote_etapa_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: lote_etapa_id_lote_etapa_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.lote_etapa_id_lote_etapa_seq OWNED BY public.lote_etapa.id_lote_etapa;


--
-- Name: lote_produccion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.lote_produccion (
    id_lote integer NOT NULL,
    id_detalle_op integer NOT NULL,
    codigo character varying(30) NOT NULL,
    cantidad_programada integer NOT NULL,
    cantidad_iniciada integer DEFAULT 0 NOT NULL,
    cantidad_terminada integer DEFAULT 0 NOT NULL,
    fecha_inicio timestamp without time zone,
    fecha_fin timestamp without time zone,
    estado character varying(30) DEFAULT 'PENDIENTE'::character varying NOT NULL,
    CONSTRAINT lote_produccion_cantidad_programada_check CHECK ((cantidad_programada > 0))
);


--
-- Name: lote_produccion_id_lote_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.lote_produccion_id_lote_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: lote_produccion_id_lote_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.lote_produccion_id_lote_seq OWNED BY public.lote_produccion.id_lote;


--
-- Name: material; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.material (
    id_material integer NOT NULL,
    id_unidad integer NOT NULL,
    codigo character varying(30) NOT NULL,
    nombre character varying(100) NOT NULL,
    descripcion character varying(300),
    costo_promedio numeric(18,4) DEFAULT 0 NOT NULL,
    estado boolean DEFAULT true NOT NULL,
    fecha_registro timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT material_costo_promedio_check CHECK ((costo_promedio >= (0)::numeric))
);


--
-- Name: material_id_material_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.material_id_material_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: material_id_material_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.material_id_material_seq OWNED BY public.material.id_material;


--
-- Name: meta_venta; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.meta_venta (
    id_meta integer NOT NULL,
    anio integer NOT NULL,
    mes integer NOT NULL,
    meta_pares integer DEFAULT 0 NOT NULL,
    meta_ingresos numeric(18,2) DEFAULT 0 NOT NULL,
    crecimiento_esperado_pct numeric(5,2) DEFAULT 0 NOT NULL,
    dias_operativos_semana integer DEFAULT 6 NOT NULL,
    observacion character varying(300),
    fecha_creacion timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT meta_venta_dias_operativos_semana_check CHECK (((dias_operativos_semana >= 1) AND (dias_operativos_semana <= 7))),
    CONSTRAINT meta_venta_mes_check CHECK (((mes >= 1) AND (mes <= 12))),
    CONSTRAINT meta_venta_meta_ingresos_check CHECK ((meta_ingresos >= (0)::numeric)),
    CONSTRAINT meta_venta_meta_pares_check CHECK ((meta_pares >= 0))
);


--
-- Name: meta_venta_id_meta_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.meta_venta_id_meta_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: meta_venta_id_meta_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.meta_venta_id_meta_seq OWNED BY public.meta_venta.id_meta;


--
-- Name: modalidad_pago; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.modalidad_pago (
    id_modalidad integer NOT NULL,
    nombre character varying(50) NOT NULL,
    tipo_calculo character varying(30) NOT NULL,
    estado boolean DEFAULT true NOT NULL
);


--
-- Name: modalidad_pago_id_modalidad_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.modalidad_pago_id_modalidad_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: modalidad_pago_id_modalidad_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.modalidad_pago_id_modalidad_seq OWNED BY public.modalidad_pago.id_modalidad;


--
-- Name: modelo; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.modelo (
    id_modelo integer NOT NULL,
    codigo character varying(30) NOT NULL,
    nombre character varying(100) NOT NULL,
    descripcion character varying(500),
    precio_base numeric(18,2) DEFAULT 0 NOT NULL,
    imagen_url character varying(500),
    estado boolean DEFAULT true NOT NULL,
    fecha_registro timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT modelo_precio_base_check CHECK ((precio_base >= (0)::numeric))
);


--
-- Name: modelo_id_modelo_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.modelo ALTER COLUMN id_modelo ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.modelo_id_modelo_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: movimiento_material; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.movimiento_material (
    id_movimiento bigint NOT NULL,
    id_material integer NOT NULL,
    id_usuario integer NOT NULL,
    tipo_movimiento character varying(30) NOT NULL,
    cantidad numeric(18,4) NOT NULL,
    stock_anterior numeric(18,4) NOT NULL,
    stock_nuevo numeric(18,4) NOT NULL,
    motivo character varying(250),
    tipo_referencia character varying(50),
    id_referencia integer,
    fecha timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT movimiento_material_cantidad_check CHECK ((cantidad > (0)::numeric))
);


--
-- Name: movimiento_material_id_movimiento_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.movimiento_material_id_movimiento_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: movimiento_material_id_movimiento_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.movimiento_material_id_movimiento_seq OWNED BY public.movimiento_material.id_movimiento;


--
-- Name: movimiento_producto; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.movimiento_producto (
    id_movimiento_producto bigint NOT NULL,
    id_variante integer NOT NULL,
    id_usuario integer NOT NULL,
    tipo_movimiento character varying(30) NOT NULL,
    cantidad integer NOT NULL,
    stock_anterior integer NOT NULL,
    stock_nuevo integer NOT NULL,
    motivo character varying(250),
    tipo_referencia character varying(50),
    id_referencia integer,
    fecha timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT movimiento_producto_cantidad_check CHECK ((cantidad > 0)),
    CONSTRAINT movimiento_producto_stock_anterior_check CHECK ((stock_anterior >= 0)),
    CONSTRAINT movimiento_producto_stock_nuevo_check CHECK ((stock_nuevo >= 0))
);


--
-- Name: movimiento_producto_id_movimiento_producto_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.movimiento_producto ALTER COLUMN id_movimiento_producto ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.movimiento_producto_id_movimiento_producto_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: movimiento_trabajador; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.movimiento_trabajador (
    id_movimiento_trabajador bigint NOT NULL,
    id_trabajador integer NOT NULL,
    id_usuario integer NOT NULL,
    id_liquidacion integer,
    tipo_movimiento character varying(30) NOT NULL,
    monto numeric(18,2) NOT NULL,
    fecha timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    motivo character varying(300),
    aplicado boolean DEFAULT false NOT NULL,
    CONSTRAINT movimiento_trabajador_monto_check CHECK ((monto > (0)::numeric))
);


--
-- Name: movimiento_trabajador_id_movimiento_trabajador_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.movimiento_trabajador_id_movimiento_trabajador_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: movimiento_trabajador_id_movimiento_trabajador_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.movimiento_trabajador_id_movimiento_trabajador_seq OWNED BY public.movimiento_trabajador.id_movimiento_trabajador;


--
-- Name: orden_compra; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.orden_compra (
    id_orden_compra integer NOT NULL,
    id_proveedor integer NOT NULL,
    id_usuario integer NOT NULL,
    codigo character varying(30) NOT NULL,
    fecha_orden timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    fecha_estimada date,
    subtotal numeric(18,2) DEFAULT 0 NOT NULL,
    total numeric(18,2) DEFAULT 0 NOT NULL,
    estado character varying(30) DEFAULT 'SOLICITADA'::character varying NOT NULL,
    observacion character varying(500)
);


--
-- Name: orden_compra_id_orden_compra_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.orden_compra_id_orden_compra_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: orden_compra_id_orden_compra_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.orden_compra_id_orden_compra_seq OWNED BY public.orden_compra.id_orden_compra;


--
-- Name: orden_produccion; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.orden_produccion (
    id_orden_produccion integer NOT NULL,
    id_pedido integer,
    id_usuario integer NOT NULL,
    codigo character varying(30) NOT NULL,
    fecha_creacion timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    fecha_inicio timestamp without time zone,
    fecha_fin timestamp without time zone,
    estado character varying(30) DEFAULT 'PENDIENTE'::character varying NOT NULL,
    observacion character varying(500)
);


--
-- Name: orden_produccion_id_orden_produccion_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.orden_produccion_id_orden_produccion_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: orden_produccion_id_orden_produccion_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.orden_produccion_id_orden_produccion_seq OWNED BY public.orden_produccion.id_orden_produccion;


--
-- Name: pago_cliente; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.pago_cliente (
    id_pago_cliente bigint NOT NULL,
    id_venta integer NOT NULL,
    id_usuario integer NOT NULL,
    fecha timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    monto numeric(18,2) NOT NULL,
    metodo_pago character varying(30) NOT NULL,
    referencia character varying(100),
    observacion character varying(300),
    CONSTRAINT pago_cliente_monto_check CHECK ((monto > (0)::numeric))
);


--
-- Name: pago_cliente_id_pago_cliente_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.pago_cliente ALTER COLUMN id_pago_cliente ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.pago_cliente_id_pago_cliente_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: pago_trabajador; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.pago_trabajador (
    id_pago_trabajador bigint NOT NULL,
    id_liquidacion integer NOT NULL,
    id_usuario integer NOT NULL,
    fecha timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    monto numeric(18,2) NOT NULL,
    metodo_pago character varying(30) NOT NULL,
    referencia character varying(100),
    observacion character varying(300),
    CONSTRAINT pago_trabajador_monto_check CHECK ((monto > (0)::numeric))
);


--
-- Name: pago_trabajador_id_pago_trabajador_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.pago_trabajador_id_pago_trabajador_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: pago_trabajador_id_pago_trabajador_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.pago_trabajador_id_pago_trabajador_seq OWNED BY public.pago_trabajador.id_pago_trabajador;


--
-- Name: pedido; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.pedido (
    id_pedido integer NOT NULL,
    id_cliente integer NOT NULL,
    id_usuario integer NOT NULL,
    codigo character varying(30) NOT NULL,
    fecha_pedido timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    fecha_entrega_estimada date,
    estado character varying(30) DEFAULT 'PENDIENTE'::character varying NOT NULL,
    subtotal numeric(18,2) DEFAULT 0 NOT NULL,
    total numeric(18,2) DEFAULT 0 NOT NULL,
    observacion character varying(500),
    CONSTRAINT pedido_subtotal_check CHECK ((subtotal >= (0)::numeric)),
    CONSTRAINT pedido_total_check CHECK ((total >= (0)::numeric))
);


--
-- Name: pedido_id_pedido_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.pedido ALTER COLUMN id_pedido ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.pedido_id_pedido_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: producto_variante; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.producto_variante (
    id_variante integer NOT NULL,
    id_modelo integer NOT NULL,
    id_talla integer NOT NULL,
    id_color integer NOT NULL,
    codigo_sku character varying(50) NOT NULL,
    precio_venta numeric(18,2),
    estado boolean DEFAULT true NOT NULL,
    imagen_url character varying(500),
    CONSTRAINT producto_variante_precio_venta_check CHECK (((precio_venta IS NULL) OR (precio_venta >= (0)::numeric)))
);


--
-- Name: producto_variante_id_variante_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.producto_variante ALTER COLUMN id_variante ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.producto_variante_id_variante_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: proveedor; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.proveedor (
    id_proveedor integer NOT NULL,
    ruc character varying(20) NOT NULL,
    razon_social character varying(150) NOT NULL,
    telefono character varying(20),
    correo character varying(150),
    direccion character varying(250),
    estado boolean DEFAULT true NOT NULL,
    fecha_registro timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: proveedor_id_proveedor_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.proveedor_id_proveedor_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: proveedor_id_proveedor_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.proveedor_id_proveedor_seq OWNED BY public.proveedor.id_proveedor;


--
-- Name: proveedor_material; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.proveedor_material (
    id_proveedor_material integer NOT NULL,
    id_proveedor integer NOT NULL,
    id_material integer NOT NULL,
    precio_referencia numeric(18,4),
    tiempo_entrega_dias integer,
    estado boolean DEFAULT true NOT NULL
);


--
-- Name: proveedor_material_id_proveedor_material_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.proveedor_material_id_proveedor_material_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: proveedor_material_id_proveedor_material_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.proveedor_material_id_proveedor_material_seq OWNED BY public.proveedor_material.id_proveedor_material;


--
-- Name: recepcion_compra; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.recepcion_compra (
    id_recepcion integer NOT NULL,
    id_orden_compra integer NOT NULL,
    id_usuario integer NOT NULL,
    fecha_recepcion timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    numero_documento character varying(50),
    observacion character varying(500)
);


--
-- Name: recepcion_compra_id_recepcion_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.recepcion_compra_id_recepcion_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: recepcion_compra_id_recepcion_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.recepcion_compra_id_recepcion_seq OWNED BY public.recepcion_compra.id_recepcion;


--
-- Name: registro_trabajo; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.registro_trabajo (
    id_registro_trabajo bigint NOT NULL,
    id_trabajador integer NOT NULL,
    id_lote integer,
    id_etapa integer,
    id_tarifa integer NOT NULL,
    id_liquidacion integer,
    fecha timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    cantidad numeric(18,4) NOT NULL,
    unidad_calculo character varying(30) NOT NULL,
    monto_generado numeric(18,2) NOT NULL,
    observacion character varying(300),
    CONSTRAINT registro_trabajo_cantidad_check CHECK ((cantidad > (0)::numeric)),
    CONSTRAINT registro_trabajo_monto_generado_check CHECK ((monto_generado >= (0)::numeric))
);


--
-- Name: registro_trabajo_id_registro_trabajo_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.registro_trabajo_id_registro_trabajo_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: registro_trabajo_id_registro_trabajo_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.registro_trabajo_id_registro_trabajo_seq OWNED BY public.registro_trabajo.id_registro_trabajo;


--
-- Name: requerimiento_material_op; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.requerimiento_material_op (
    id_requerimiento bigint NOT NULL,
    id_detalle_op integer NOT NULL,
    id_material integer NOT NULL,
    cantidad_requerida numeric(18,4) NOT NULL,
    cantidad_disponible numeric(18,4) DEFAULT 0 NOT NULL,
    cantidad_faltante numeric(18,4) DEFAULT 0 NOT NULL,
    fecha_calculo timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: requerimiento_material_op_id_requerimiento_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.requerimiento_material_op_id_requerimiento_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: requerimiento_material_op_id_requerimiento_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.requerimiento_material_op_id_requerimiento_seq OWNED BY public.requerimiento_material_op.id_requerimiento;


--
-- Name: rol; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.rol (
    id_rol integer NOT NULL,
    nombre character varying(50) NOT NULL,
    descripcion character varying(200),
    estado boolean DEFAULT true NOT NULL,
    fecha_creacion timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: rol_id_rol_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.rol ALTER COLUMN id_rol ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.rol_id_rol_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: talla; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.talla (
    id_talla integer NOT NULL,
    nombre character varying(10) NOT NULL,
    orden integer DEFAULT 0 NOT NULL,
    estado boolean DEFAULT true NOT NULL
);


--
-- Name: talla_id_talla_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.talla ALTER COLUMN id_talla ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.talla_id_talla_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: tarifa_trabajador; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.tarifa_trabajador (
    id_tarifa integer NOT NULL,
    id_trabajador integer NOT NULL,
    id_modalidad integer NOT NULL,
    id_etapa integer,
    monto numeric(18,2) NOT NULL,
    fecha_inicio date NOT NULL,
    fecha_fin date,
    estado boolean DEFAULT true NOT NULL,
    CONSTRAINT tarifa_trabajador_monto_check CHECK ((monto >= (0)::numeric))
);


--
-- Name: tarifa_trabajador_id_tarifa_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.tarifa_trabajador_id_tarifa_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: tarifa_trabajador_id_tarifa_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.tarifa_trabajador_id_tarifa_seq OWNED BY public.tarifa_trabajador.id_tarifa;


--
-- Name: tipo_defecto; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.tipo_defecto (
    id_tipo_defecto integer NOT NULL,
    nombre character varying(100) NOT NULL,
    descripcion character varying(300),
    estado boolean DEFAULT true NOT NULL
);


--
-- Name: tipo_defecto_id_tipo_defecto_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.tipo_defecto_id_tipo_defecto_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: tipo_defecto_id_tipo_defecto_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.tipo_defecto_id_tipo_defecto_seq OWNED BY public.tipo_defecto.id_tipo_defecto;


--
-- Name: trabajador; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.trabajador (
    id_trabajador integer NOT NULL,
    id_area integer NOT NULL,
    tipo_documento character varying(10) NOT NULL,
    numero_documento character varying(20) NOT NULL,
    nombres character varying(100) NOT NULL,
    apellidos character varying(100) NOT NULL,
    telefono character varying(20),
    direccion character varying(250),
    fecha_ingreso date NOT NULL,
    especialidad character varying(100),
    estado boolean DEFAULT true NOT NULL,
    fecha_registro timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: trabajador_id_trabajador_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.trabajador_id_trabajador_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: trabajador_id_trabajador_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.trabajador_id_trabajador_seq OWNED BY public.trabajador.id_trabajador;


--
-- Name: unidad_medida; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.unidad_medida (
    id_unidad integer NOT NULL,
    nombre character varying(50) NOT NULL,
    abreviatura character varying(10) NOT NULL,
    estado boolean DEFAULT true NOT NULL
);


--
-- Name: unidad_medida_id_unidad_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.unidad_medida_id_unidad_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: unidad_medida_id_unidad_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.unidad_medida_id_unidad_seq OWNED BY public.unidad_medida.id_unidad;


--
-- Name: usuario; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.usuario (
    id_usuario integer NOT NULL,
    id_rol integer NOT NULL,
    nombres character varying(100) NOT NULL,
    apellidos character varying(100) NOT NULL,
    correo character varying(150) NOT NULL,
    nombre_usuario character varying(50) NOT NULL,
    password_hash character varying(255) NOT NULL,
    estado boolean DEFAULT true NOT NULL,
    fecha_creacion timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    ultimo_acceso timestamp without time zone
);


--
-- Name: usuario_id_usuario_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.usuario ALTER COLUMN id_usuario ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.usuario_id_usuario_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: venta; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.venta (
    id_venta integer NOT NULL,
    id_cliente integer NOT NULL,
    id_usuario integer NOT NULL,
    id_pedido integer,
    codigo character varying(30) NOT NULL,
    fecha timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    tipo_venta character varying(20) DEFAULT 'CONTADO'::character varying NOT NULL,
    fecha_vencimiento date,
    subtotal numeric(18,2) DEFAULT 0 NOT NULL,
    total numeric(18,2) DEFAULT 0 NOT NULL,
    estado_pago character varying(20) DEFAULT 'PENDIENTE'::character varying NOT NULL,
    estado character varying(20) DEFAULT 'ACTIVA'::character varying NOT NULL,
    CONSTRAINT venta_subtotal_check CHECK ((subtotal >= (0)::numeric)),
    CONSTRAINT venta_total_check CHECK ((total >= (0)::numeric))
);


--
-- Name: venta_id_venta_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.venta ALTER COLUMN id_venta ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.venta_id_venta_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: vw_cuentas_por_cobrar; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.vw_cuentas_por_cobrar AS
 SELECT v.id_venta,
    v.codigo AS codigo_venta,
    c.id_cliente,
    c.nombre_razon_social AS cliente,
    v.tipo_venta,
    v.fecha AS fecha_venta,
    v.fecha_vencimiento,
    v.total,
    COALESCE(sum(p.monto), (0)::numeric) AS pagado,
    (v.total - COALESCE(sum(p.monto), (0)::numeric)) AS saldo,
        CASE
            WHEN ((v.fecha_vencimiento IS NOT NULL) AND ((v.total - COALESCE(sum(p.monto), (0)::numeric)) > (0)::numeric) AND (CURRENT_DATE > v.fecha_vencimiento)) THEN (CURRENT_DATE - v.fecha_vencimiento)
            ELSE 0
        END AS dias_atraso,
        CASE
            WHEN ((v.total - COALESCE(sum(p.monto), (0)::numeric)) <= (0)::numeric) THEN 'PAGADO'::text
            WHEN ((v.fecha_vencimiento IS NOT NULL) AND (CURRENT_DATE > v.fecha_vencimiento)) THEN 'VENCIDO'::text
            WHEN (COALESCE(sum(p.monto), (0)::numeric) > (0)::numeric) THEN 'PARCIAL'::text
            ELSE 'PENDIENTE'::text
        END AS estado_calculado
   FROM ((public.venta v
     JOIN public.cliente c ON ((c.id_cliente = v.id_cliente)))
     LEFT JOIN public.pago_cliente p ON ((p.id_venta = v.id_venta)))
  WHERE ((v.estado)::text = 'ACTIVA'::text)
  GROUP BY v.id_venta, v.codigo, c.id_cliente, c.nombre_razon_social, v.tipo_venta, v.fecha, v.fecha_vencimiento, v.total;


--
-- Name: vw_cuentas_por_pagar_trabajadores; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.vw_cuentas_por_pagar_trabajadores AS
SELECT
    NULL::integer AS id_liquidacion,
    NULL::integer AS id_trabajador,
    NULL::text AS trabajador,
    NULL::date AS fecha_inicio,
    NULL::date AS fecha_fin,
    NULL::numeric(18,2) AS monto_neto,
    NULL::numeric AS pagado,
    NULL::numeric AS pendiente,
    NULL::character varying(20) AS estado;


--
-- Name: area id_area; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.area ALTER COLUMN id_area SET DEFAULT nextval('public.area_id_area_seq'::regclass);


--
-- Name: auditoria id_auditoria; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.auditoria ALTER COLUMN id_auditoria SET DEFAULT nextval('public.auditoria_id_auditoria_seq'::regclass);


--
-- Name: consumo_material_lote id_consumo; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.consumo_material_lote ALTER COLUMN id_consumo SET DEFAULT nextval('public.consumo_material_lote_id_consumo_seq'::regclass);


--
-- Name: control_calidad id_control; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.control_calidad ALTER COLUMN id_control SET DEFAULT nextval('public.control_calidad_id_control_seq'::regclass);


--
-- Name: detalle_defecto id_detalle_defecto; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_defecto ALTER COLUMN id_detalle_defecto SET DEFAULT nextval('public.detalle_defecto_id_detalle_defecto_seq'::regclass);


--
-- Name: detalle_devolucion id_detalle_devolucion; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_devolucion ALTER COLUMN id_detalle_devolucion SET DEFAULT nextval('public.detalle_devolucion_id_detalle_devolucion_seq'::regclass);


--
-- Name: detalle_ficha_tecnica id_detalle_ficha; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_ficha_tecnica ALTER COLUMN id_detalle_ficha SET DEFAULT nextval('public.detalle_ficha_tecnica_id_detalle_ficha_seq'::regclass);


--
-- Name: detalle_orden_compra id_detalle_compra; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_orden_compra ALTER COLUMN id_detalle_compra SET DEFAULT nextval('public.detalle_orden_compra_id_detalle_compra_seq'::regclass);


--
-- Name: detalle_orden_produccion id_detalle_op; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_orden_produccion ALTER COLUMN id_detalle_op SET DEFAULT nextval('public.detalle_orden_produccion_id_detalle_op_seq'::regclass);


--
-- Name: detalle_recepcion id_detalle_recepcion; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_recepcion ALTER COLUMN id_detalle_recepcion SET DEFAULT nextval('public.detalle_recepcion_id_detalle_recepcion_seq'::regclass);


--
-- Name: devolucion_cliente id_devolucion; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.devolucion_cliente ALTER COLUMN id_devolucion SET DEFAULT nextval('public.devolucion_cliente_id_devolucion_seq'::regclass);


--
-- Name: etapa_produccion id_etapa; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.etapa_produccion ALTER COLUMN id_etapa SET DEFAULT nextval('public.etapa_produccion_id_etapa_seq'::regclass);


--
-- Name: ficha_tecnica id_ficha; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ficha_tecnica ALTER COLUMN id_ficha SET DEFAULT nextval('public.ficha_tecnica_id_ficha_seq'::regclass);


--
-- Name: inventario_material id_inventario_material; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inventario_material ALTER COLUMN id_inventario_material SET DEFAULT nextval('public.inventario_material_id_inventario_material_seq'::regclass);


--
-- Name: liquidacion_trabajador id_liquidacion; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.liquidacion_trabajador ALTER COLUMN id_liquidacion SET DEFAULT nextval('public.liquidacion_trabajador_id_liquidacion_seq'::regclass);


--
-- Name: lote_etapa id_lote_etapa; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lote_etapa ALTER COLUMN id_lote_etapa SET DEFAULT nextval('public.lote_etapa_id_lote_etapa_seq'::regclass);


--
-- Name: lote_produccion id_lote; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lote_produccion ALTER COLUMN id_lote SET DEFAULT nextval('public.lote_produccion_id_lote_seq'::regclass);


--
-- Name: material id_material; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.material ALTER COLUMN id_material SET DEFAULT nextval('public.material_id_material_seq'::regclass);


--
-- Name: meta_venta id_meta; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meta_venta ALTER COLUMN id_meta SET DEFAULT nextval('public.meta_venta_id_meta_seq'::regclass);


--
-- Name: modalidad_pago id_modalidad; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.modalidad_pago ALTER COLUMN id_modalidad SET DEFAULT nextval('public.modalidad_pago_id_modalidad_seq'::regclass);


--
-- Name: movimiento_material id_movimiento; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.movimiento_material ALTER COLUMN id_movimiento SET DEFAULT nextval('public.movimiento_material_id_movimiento_seq'::regclass);


--
-- Name: movimiento_trabajador id_movimiento_trabajador; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.movimiento_trabajador ALTER COLUMN id_movimiento_trabajador SET DEFAULT nextval('public.movimiento_trabajador_id_movimiento_trabajador_seq'::regclass);


--
-- Name: orden_compra id_orden_compra; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.orden_compra ALTER COLUMN id_orden_compra SET DEFAULT nextval('public.orden_compra_id_orden_compra_seq'::regclass);


--
-- Name: orden_produccion id_orden_produccion; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.orden_produccion ALTER COLUMN id_orden_produccion SET DEFAULT nextval('public.orden_produccion_id_orden_produccion_seq'::regclass);


--
-- Name: pago_trabajador id_pago_trabajador; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pago_trabajador ALTER COLUMN id_pago_trabajador SET DEFAULT nextval('public.pago_trabajador_id_pago_trabajador_seq'::regclass);


--
-- Name: proveedor id_proveedor; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.proveedor ALTER COLUMN id_proveedor SET DEFAULT nextval('public.proveedor_id_proveedor_seq'::regclass);


--
-- Name: proveedor_material id_proveedor_material; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.proveedor_material ALTER COLUMN id_proveedor_material SET DEFAULT nextval('public.proveedor_material_id_proveedor_material_seq'::regclass);


--
-- Name: recepcion_compra id_recepcion; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.recepcion_compra ALTER COLUMN id_recepcion SET DEFAULT nextval('public.recepcion_compra_id_recepcion_seq'::regclass);


--
-- Name: registro_trabajo id_registro_trabajo; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.registro_trabajo ALTER COLUMN id_registro_trabajo SET DEFAULT nextval('public.registro_trabajo_id_registro_trabajo_seq'::regclass);


--
-- Name: requerimiento_material_op id_requerimiento; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.requerimiento_material_op ALTER COLUMN id_requerimiento SET DEFAULT nextval('public.requerimiento_material_op_id_requerimiento_seq'::regclass);


--
-- Name: tarifa_trabajador id_tarifa; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tarifa_trabajador ALTER COLUMN id_tarifa SET DEFAULT nextval('public.tarifa_trabajador_id_tarifa_seq'::regclass);


--
-- Name: tipo_defecto id_tipo_defecto; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tipo_defecto ALTER COLUMN id_tipo_defecto SET DEFAULT nextval('public.tipo_defecto_id_tipo_defecto_seq'::regclass);


--
-- Name: trabajador id_trabajador; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.trabajador ALTER COLUMN id_trabajador SET DEFAULT nextval('public.trabajador_id_trabajador_seq'::regclass);


--
-- Name: unidad_medida id_unidad; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.unidad_medida ALTER COLUMN id_unidad SET DEFAULT nextval('public.unidad_medida_id_unidad_seq'::regclass);


--
-- Name: area area_nombre_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.area
    ADD CONSTRAINT area_nombre_key UNIQUE (nombre);


--
-- Name: area area_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.area
    ADD CONSTRAINT area_pkey PRIMARY KEY (id_area);


--
-- Name: auditoria auditoria_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.auditoria
    ADD CONSTRAINT auditoria_pkey PRIMARY KEY (id_auditoria);


--
-- Name: cliente cliente_numero_documento_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.cliente
    ADD CONSTRAINT cliente_numero_documento_key UNIQUE (numero_documento);


--
-- Name: cliente cliente_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.cliente
    ADD CONSTRAINT cliente_pkey PRIMARY KEY (id_cliente);


--
-- Name: color color_nombre_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.color
    ADD CONSTRAINT color_nombre_key UNIQUE (nombre);


--
-- Name: color color_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.color
    ADD CONSTRAINT color_pkey PRIMARY KEY (id_color);


--
-- Name: consumo_material_lote consumo_material_lote_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.consumo_material_lote
    ADD CONSTRAINT consumo_material_lote_pkey PRIMARY KEY (id_consumo);


--
-- Name: control_calidad control_calidad_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.control_calidad
    ADD CONSTRAINT control_calidad_pkey PRIMARY KEY (id_control);


--
-- Name: detalle_defecto detalle_defecto_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_defecto
    ADD CONSTRAINT detalle_defecto_pkey PRIMARY KEY (id_detalle_defecto);


--
-- Name: detalle_devolucion detalle_devolucion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_devolucion
    ADD CONSTRAINT detalle_devolucion_pkey PRIMARY KEY (id_detalle_devolucion);


--
-- Name: detalle_ficha_tecnica detalle_ficha_tecnica_id_ficha_id_material_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_ficha_tecnica
    ADD CONSTRAINT detalle_ficha_tecnica_id_ficha_id_material_key UNIQUE (id_ficha, id_material);


--
-- Name: detalle_ficha_tecnica detalle_ficha_tecnica_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_ficha_tecnica
    ADD CONSTRAINT detalle_ficha_tecnica_pkey PRIMARY KEY (id_detalle_ficha);


--
-- Name: detalle_orden_compra detalle_orden_compra_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_orden_compra
    ADD CONSTRAINT detalle_orden_compra_pkey PRIMARY KEY (id_detalle_compra);


--
-- Name: detalle_orden_produccion detalle_orden_produccion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_orden_produccion
    ADD CONSTRAINT detalle_orden_produccion_pkey PRIMARY KEY (id_detalle_op);


--
-- Name: detalle_pedido detalle_pedido_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_pedido
    ADD CONSTRAINT detalle_pedido_pkey PRIMARY KEY (id_detalle_pedido);


--
-- Name: detalle_recepcion detalle_recepcion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_recepcion
    ADD CONSTRAINT detalle_recepcion_pkey PRIMARY KEY (id_detalle_recepcion);


--
-- Name: detalle_venta detalle_venta_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_venta
    ADD CONSTRAINT detalle_venta_pkey PRIMARY KEY (id_detalle_venta);


--
-- Name: devolucion_cliente devolucion_cliente_codigo_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.devolucion_cliente
    ADD CONSTRAINT devolucion_cliente_codigo_key UNIQUE (codigo);


--
-- Name: devolucion_cliente devolucion_cliente_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.devolucion_cliente
    ADD CONSTRAINT devolucion_cliente_pkey PRIMARY KEY (id_devolucion);


--
-- Name: etapa_produccion etapa_produccion_nombre_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.etapa_produccion
    ADD CONSTRAINT etapa_produccion_nombre_key UNIQUE (nombre);


--
-- Name: etapa_produccion etapa_produccion_orden_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.etapa_produccion
    ADD CONSTRAINT etapa_produccion_orden_key UNIQUE (orden);


--
-- Name: etapa_produccion etapa_produccion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.etapa_produccion
    ADD CONSTRAINT etapa_produccion_pkey PRIMARY KEY (id_etapa);


--
-- Name: ficha_tecnica ficha_tecnica_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ficha_tecnica
    ADD CONSTRAINT ficha_tecnica_pkey PRIMARY KEY (id_ficha);


--
-- Name: inventario_material inventario_material_id_material_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inventario_material
    ADD CONSTRAINT inventario_material_id_material_key UNIQUE (id_material);


--
-- Name: inventario_material inventario_material_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inventario_material
    ADD CONSTRAINT inventario_material_pkey PRIMARY KEY (id_inventario_material);


--
-- Name: inventario_producto inventario_producto_id_variante_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inventario_producto
    ADD CONSTRAINT inventario_producto_id_variante_key UNIQUE (id_variante);


--
-- Name: inventario_producto inventario_producto_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inventario_producto
    ADD CONSTRAINT inventario_producto_pkey PRIMARY KEY (id_inventario_producto);


--
-- Name: liquidacion_trabajador liquidacion_trabajador_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.liquidacion_trabajador
    ADD CONSTRAINT liquidacion_trabajador_pkey PRIMARY KEY (id_liquidacion);


--
-- Name: lote_etapa lote_etapa_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lote_etapa
    ADD CONSTRAINT lote_etapa_pkey PRIMARY KEY (id_lote_etapa);


--
-- Name: lote_produccion lote_produccion_codigo_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lote_produccion
    ADD CONSTRAINT lote_produccion_codigo_key UNIQUE (codigo);


--
-- Name: lote_produccion lote_produccion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lote_produccion
    ADD CONSTRAINT lote_produccion_pkey PRIMARY KEY (id_lote);


--
-- Name: material material_codigo_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.material
    ADD CONSTRAINT material_codigo_key UNIQUE (codigo);


--
-- Name: material material_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.material
    ADD CONSTRAINT material_pkey PRIMARY KEY (id_material);


--
-- Name: meta_venta meta_venta_anio_mes_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meta_venta
    ADD CONSTRAINT meta_venta_anio_mes_key UNIQUE (anio, mes);


--
-- Name: meta_venta meta_venta_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meta_venta
    ADD CONSTRAINT meta_venta_pkey PRIMARY KEY (id_meta);


--
-- Name: modalidad_pago modalidad_pago_nombre_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.modalidad_pago
    ADD CONSTRAINT modalidad_pago_nombre_key UNIQUE (nombre);


--
-- Name: modalidad_pago modalidad_pago_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.modalidad_pago
    ADD CONSTRAINT modalidad_pago_pkey PRIMARY KEY (id_modalidad);


--
-- Name: modelo modelo_codigo_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.modelo
    ADD CONSTRAINT modelo_codigo_key UNIQUE (codigo);


--
-- Name: modelo modelo_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.modelo
    ADD CONSTRAINT modelo_pkey PRIMARY KEY (id_modelo);


--
-- Name: movimiento_material movimiento_material_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.movimiento_material
    ADD CONSTRAINT movimiento_material_pkey PRIMARY KEY (id_movimiento);


--
-- Name: movimiento_producto movimiento_producto_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.movimiento_producto
    ADD CONSTRAINT movimiento_producto_pkey PRIMARY KEY (id_movimiento_producto);


--
-- Name: movimiento_trabajador movimiento_trabajador_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.movimiento_trabajador
    ADD CONSTRAINT movimiento_trabajador_pkey PRIMARY KEY (id_movimiento_trabajador);


--
-- Name: orden_compra orden_compra_codigo_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.orden_compra
    ADD CONSTRAINT orden_compra_codigo_key UNIQUE (codigo);


--
-- Name: orden_compra orden_compra_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.orden_compra
    ADD CONSTRAINT orden_compra_pkey PRIMARY KEY (id_orden_compra);


--
-- Name: orden_produccion orden_produccion_codigo_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.orden_produccion
    ADD CONSTRAINT orden_produccion_codigo_key UNIQUE (codigo);


--
-- Name: orden_produccion orden_produccion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.orden_produccion
    ADD CONSTRAINT orden_produccion_pkey PRIMARY KEY (id_orden_produccion);


--
-- Name: pago_cliente pago_cliente_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pago_cliente
    ADD CONSTRAINT pago_cliente_pkey PRIMARY KEY (id_pago_cliente);


--
-- Name: pago_trabajador pago_trabajador_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pago_trabajador
    ADD CONSTRAINT pago_trabajador_pkey PRIMARY KEY (id_pago_trabajador);


--
-- Name: pedido pedido_codigo_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pedido
    ADD CONSTRAINT pedido_codigo_key UNIQUE (codigo);


--
-- Name: pedido pedido_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pedido
    ADD CONSTRAINT pedido_pkey PRIMARY KEY (id_pedido);


--
-- Name: producto_variante producto_variante_codigo_sku_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.producto_variante
    ADD CONSTRAINT producto_variante_codigo_sku_key UNIQUE (codigo_sku);


--
-- Name: producto_variante producto_variante_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.producto_variante
    ADD CONSTRAINT producto_variante_pkey PRIMARY KEY (id_variante);


--
-- Name: proveedor_material proveedor_material_id_proveedor_id_material_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.proveedor_material
    ADD CONSTRAINT proveedor_material_id_proveedor_id_material_key UNIQUE (id_proveedor, id_material);


--
-- Name: proveedor_material proveedor_material_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.proveedor_material
    ADD CONSTRAINT proveedor_material_pkey PRIMARY KEY (id_proveedor_material);


--
-- Name: proveedor proveedor_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.proveedor
    ADD CONSTRAINT proveedor_pkey PRIMARY KEY (id_proveedor);


--
-- Name: proveedor proveedor_ruc_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.proveedor
    ADD CONSTRAINT proveedor_ruc_key UNIQUE (ruc);


--
-- Name: recepcion_compra recepcion_compra_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.recepcion_compra
    ADD CONSTRAINT recepcion_compra_pkey PRIMARY KEY (id_recepcion);


--
-- Name: registro_trabajo registro_trabajo_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.registro_trabajo
    ADD CONSTRAINT registro_trabajo_pkey PRIMARY KEY (id_registro_trabajo);


--
-- Name: requerimiento_material_op requerimiento_material_op_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.requerimiento_material_op
    ADD CONSTRAINT requerimiento_material_op_pkey PRIMARY KEY (id_requerimiento);


--
-- Name: rol rol_nombre_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rol
    ADD CONSTRAINT rol_nombre_key UNIQUE (nombre);


--
-- Name: rol rol_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rol
    ADD CONSTRAINT rol_pkey PRIMARY KEY (id_rol);


--
-- Name: talla talla_nombre_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.talla
    ADD CONSTRAINT talla_nombre_key UNIQUE (nombre);


--
-- Name: talla talla_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.talla
    ADD CONSTRAINT talla_pkey PRIMARY KEY (id_talla);


--
-- Name: tarifa_trabajador tarifa_trabajador_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tarifa_trabajador
    ADD CONSTRAINT tarifa_trabajador_pkey PRIMARY KEY (id_tarifa);


--
-- Name: tipo_defecto tipo_defecto_nombre_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tipo_defecto
    ADD CONSTRAINT tipo_defecto_nombre_key UNIQUE (nombre);


--
-- Name: tipo_defecto tipo_defecto_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tipo_defecto
    ADD CONSTRAINT tipo_defecto_pkey PRIMARY KEY (id_tipo_defecto);


--
-- Name: trabajador trabajador_numero_documento_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.trabajador
    ADD CONSTRAINT trabajador_numero_documento_key UNIQUE (numero_documento);


--
-- Name: trabajador trabajador_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.trabajador
    ADD CONSTRAINT trabajador_pkey PRIMARY KEY (id_trabajador);


--
-- Name: unidad_medida unidad_medida_abreviatura_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.unidad_medida
    ADD CONSTRAINT unidad_medida_abreviatura_key UNIQUE (abreviatura);


--
-- Name: unidad_medida unidad_medida_nombre_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.unidad_medida
    ADD CONSTRAINT unidad_medida_nombre_key UNIQUE (nombre);


--
-- Name: unidad_medida unidad_medida_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.unidad_medida
    ADD CONSTRAINT unidad_medida_pkey PRIMARY KEY (id_unidad);


--
-- Name: producto_variante uq_variante_modelo_talla_color; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.producto_variante
    ADD CONSTRAINT uq_variante_modelo_talla_color UNIQUE (id_modelo, id_talla, id_color);


--
-- Name: usuario usuario_correo_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.usuario
    ADD CONSTRAINT usuario_correo_key UNIQUE (correo);


--
-- Name: usuario usuario_nombre_usuario_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.usuario
    ADD CONSTRAINT usuario_nombre_usuario_key UNIQUE (nombre_usuario);


--
-- Name: usuario usuario_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.usuario
    ADD CONSTRAINT usuario_pkey PRIMARY KEY (id_usuario);


--
-- Name: venta venta_codigo_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.venta
    ADD CONSTRAINT venta_codigo_key UNIQUE (codigo);


--
-- Name: venta venta_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.venta
    ADD CONSTRAINT venta_pkey PRIMARY KEY (id_venta);


--
-- Name: vw_cuentas_por_pagar_trabajadores _RETURN; Type: RULE; Schema: public; Owner: -
--

CREATE OR REPLACE VIEW public.vw_cuentas_por_pagar_trabajadores AS
 SELECT l.id_liquidacion,
    t.id_trabajador,
    (((t.nombres)::text || ' '::text) || (t.apellidos)::text) AS trabajador,
    l.fecha_inicio,
    l.fecha_fin,
    l.monto_neto,
    COALESCE(sum(p.monto), (0)::numeric) AS pagado,
    GREATEST((l.monto_neto - COALESCE(sum(p.monto), (0)::numeric)), (0)::numeric) AS pendiente,
    l.estado
   FROM ((public.liquidacion_trabajador l
     JOIN public.trabajador t ON ((t.id_trabajador = l.id_trabajador)))
     LEFT JOIN public.pago_trabajador p ON ((p.id_liquidacion = l.id_liquidacion)))
  GROUP BY l.id_liquidacion, t.id_trabajador, t.nombres, t.apellidos;


--
-- Name: auditoria auditoria_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.auditoria
    ADD CONSTRAINT auditoria_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario);


--
-- Name: consumo_material_lote consumo_material_lote_id_lote_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.consumo_material_lote
    ADD CONSTRAINT consumo_material_lote_id_lote_fkey FOREIGN KEY (id_lote) REFERENCES public.lote_produccion(id_lote);


--
-- Name: consumo_material_lote consumo_material_lote_id_material_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.consumo_material_lote
    ADD CONSTRAINT consumo_material_lote_id_material_fkey FOREIGN KEY (id_material) REFERENCES public.material(id_material);


--
-- Name: control_calidad control_calidad_id_lote_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.control_calidad
    ADD CONSTRAINT control_calidad_id_lote_fkey FOREIGN KEY (id_lote) REFERENCES public.lote_produccion(id_lote);


--
-- Name: control_calidad control_calidad_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.control_calidad
    ADD CONSTRAINT control_calidad_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario);


--
-- Name: detalle_defecto detalle_defecto_id_control_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_defecto
    ADD CONSTRAINT detalle_defecto_id_control_fkey FOREIGN KEY (id_control) REFERENCES public.control_calidad(id_control);


--
-- Name: detalle_defecto detalle_defecto_id_tipo_defecto_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_defecto
    ADD CONSTRAINT detalle_defecto_id_tipo_defecto_fkey FOREIGN KEY (id_tipo_defecto) REFERENCES public.tipo_defecto(id_tipo_defecto);


--
-- Name: detalle_devolucion detalle_devolucion_id_devolucion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_devolucion
    ADD CONSTRAINT detalle_devolucion_id_devolucion_fkey FOREIGN KEY (id_devolucion) REFERENCES public.devolucion_cliente(id_devolucion) ON DELETE CASCADE;


--
-- Name: detalle_devolucion detalle_devolucion_id_variante_cambio_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_devolucion
    ADD CONSTRAINT detalle_devolucion_id_variante_cambio_fkey FOREIGN KEY (id_variante_cambio) REFERENCES public.producto_variante(id_variante);


--
-- Name: detalle_devolucion detalle_devolucion_id_variante_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_devolucion
    ADD CONSTRAINT detalle_devolucion_id_variante_fkey FOREIGN KEY (id_variante) REFERENCES public.producto_variante(id_variante);


--
-- Name: detalle_ficha_tecnica detalle_ficha_tecnica_id_ficha_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_ficha_tecnica
    ADD CONSTRAINT detalle_ficha_tecnica_id_ficha_fkey FOREIGN KEY (id_ficha) REFERENCES public.ficha_tecnica(id_ficha) ON DELETE CASCADE;


--
-- Name: detalle_ficha_tecnica detalle_ficha_tecnica_id_material_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_ficha_tecnica
    ADD CONSTRAINT detalle_ficha_tecnica_id_material_fkey FOREIGN KEY (id_material) REFERENCES public.material(id_material);


--
-- Name: detalle_orden_compra detalle_orden_compra_id_material_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_orden_compra
    ADD CONSTRAINT detalle_orden_compra_id_material_fkey FOREIGN KEY (id_material) REFERENCES public.material(id_material);


--
-- Name: detalle_orden_compra detalle_orden_compra_id_orden_compra_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_orden_compra
    ADD CONSTRAINT detalle_orden_compra_id_orden_compra_fkey FOREIGN KEY (id_orden_compra) REFERENCES public.orden_compra(id_orden_compra);


--
-- Name: detalle_orden_produccion detalle_orden_produccion_id_ficha_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_orden_produccion
    ADD CONSTRAINT detalle_orden_produccion_id_ficha_fkey FOREIGN KEY (id_ficha) REFERENCES public.ficha_tecnica(id_ficha);


--
-- Name: detalle_orden_produccion detalle_orden_produccion_id_orden_produccion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_orden_produccion
    ADD CONSTRAINT detalle_orden_produccion_id_orden_produccion_fkey FOREIGN KEY (id_orden_produccion) REFERENCES public.orden_produccion(id_orden_produccion);


--
-- Name: detalle_orden_produccion detalle_orden_produccion_id_variante_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_orden_produccion
    ADD CONSTRAINT detalle_orden_produccion_id_variante_fkey FOREIGN KEY (id_variante) REFERENCES public.producto_variante(id_variante);


--
-- Name: detalle_pedido detalle_pedido_id_pedido_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_pedido
    ADD CONSTRAINT detalle_pedido_id_pedido_fkey FOREIGN KEY (id_pedido) REFERENCES public.pedido(id_pedido);


--
-- Name: detalle_pedido detalle_pedido_id_variante_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_pedido
    ADD CONSTRAINT detalle_pedido_id_variante_fkey FOREIGN KEY (id_variante) REFERENCES public.producto_variante(id_variante);


--
-- Name: detalle_recepcion detalle_recepcion_id_detalle_compra_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_recepcion
    ADD CONSTRAINT detalle_recepcion_id_detalle_compra_fkey FOREIGN KEY (id_detalle_compra) REFERENCES public.detalle_orden_compra(id_detalle_compra);


--
-- Name: detalle_recepcion detalle_recepcion_id_recepcion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_recepcion
    ADD CONSTRAINT detalle_recepcion_id_recepcion_fkey FOREIGN KEY (id_recepcion) REFERENCES public.recepcion_compra(id_recepcion);


--
-- Name: detalle_venta detalle_venta_id_variante_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_venta
    ADD CONSTRAINT detalle_venta_id_variante_fkey FOREIGN KEY (id_variante) REFERENCES public.producto_variante(id_variante);


--
-- Name: detalle_venta detalle_venta_id_venta_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.detalle_venta
    ADD CONSTRAINT detalle_venta_id_venta_fkey FOREIGN KEY (id_venta) REFERENCES public.venta(id_venta);


--
-- Name: devolucion_cliente devolucion_cliente_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.devolucion_cliente
    ADD CONSTRAINT devolucion_cliente_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario);


--
-- Name: devolucion_cliente devolucion_cliente_id_venta_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.devolucion_cliente
    ADD CONSTRAINT devolucion_cliente_id_venta_fkey FOREIGN KEY (id_venta) REFERENCES public.venta(id_venta);


--
-- Name: ficha_tecnica ficha_tecnica_id_modelo_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ficha_tecnica
    ADD CONSTRAINT ficha_tecnica_id_modelo_fkey FOREIGN KEY (id_modelo) REFERENCES public.modelo(id_modelo);


--
-- Name: inventario_material inventario_material_id_material_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inventario_material
    ADD CONSTRAINT inventario_material_id_material_fkey FOREIGN KEY (id_material) REFERENCES public.material(id_material);


--
-- Name: inventario_producto inventario_producto_id_variante_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inventario_producto
    ADD CONSTRAINT inventario_producto_id_variante_fkey FOREIGN KEY (id_variante) REFERENCES public.producto_variante(id_variante);


--
-- Name: liquidacion_trabajador liquidacion_trabajador_id_trabajador_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.liquidacion_trabajador
    ADD CONSTRAINT liquidacion_trabajador_id_trabajador_fkey FOREIGN KEY (id_trabajador) REFERENCES public.trabajador(id_trabajador);


--
-- Name: lote_etapa lote_etapa_id_etapa_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lote_etapa
    ADD CONSTRAINT lote_etapa_id_etapa_fkey FOREIGN KEY (id_etapa) REFERENCES public.etapa_produccion(id_etapa);


--
-- Name: lote_etapa lote_etapa_id_lote_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lote_etapa
    ADD CONSTRAINT lote_etapa_id_lote_fkey FOREIGN KEY (id_lote) REFERENCES public.lote_produccion(id_lote);


--
-- Name: lote_etapa lote_etapa_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lote_etapa
    ADD CONSTRAINT lote_etapa_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario);


--
-- Name: lote_produccion lote_produccion_id_detalle_op_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lote_produccion
    ADD CONSTRAINT lote_produccion_id_detalle_op_fkey FOREIGN KEY (id_detalle_op) REFERENCES public.detalle_orden_produccion(id_detalle_op);


--
-- Name: material material_id_unidad_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.material
    ADD CONSTRAINT material_id_unidad_fkey FOREIGN KEY (id_unidad) REFERENCES public.unidad_medida(id_unidad);


--
-- Name: movimiento_material movimiento_material_id_material_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.movimiento_material
    ADD CONSTRAINT movimiento_material_id_material_fkey FOREIGN KEY (id_material) REFERENCES public.material(id_material);


--
-- Name: movimiento_material movimiento_material_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.movimiento_material
    ADD CONSTRAINT movimiento_material_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario);


--
-- Name: movimiento_producto movimiento_producto_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.movimiento_producto
    ADD CONSTRAINT movimiento_producto_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario);


--
-- Name: movimiento_producto movimiento_producto_id_variante_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.movimiento_producto
    ADD CONSTRAINT movimiento_producto_id_variante_fkey FOREIGN KEY (id_variante) REFERENCES public.producto_variante(id_variante);


--
-- Name: movimiento_trabajador movimiento_trabajador_id_liquidacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.movimiento_trabajador
    ADD CONSTRAINT movimiento_trabajador_id_liquidacion_fkey FOREIGN KEY (id_liquidacion) REFERENCES public.liquidacion_trabajador(id_liquidacion);


--
-- Name: movimiento_trabajador movimiento_trabajador_id_trabajador_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.movimiento_trabajador
    ADD CONSTRAINT movimiento_trabajador_id_trabajador_fkey FOREIGN KEY (id_trabajador) REFERENCES public.trabajador(id_trabajador);


--
-- Name: movimiento_trabajador movimiento_trabajador_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.movimiento_trabajador
    ADD CONSTRAINT movimiento_trabajador_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario);


--
-- Name: orden_compra orden_compra_id_proveedor_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.orden_compra
    ADD CONSTRAINT orden_compra_id_proveedor_fkey FOREIGN KEY (id_proveedor) REFERENCES public.proveedor(id_proveedor);


--
-- Name: orden_compra orden_compra_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.orden_compra
    ADD CONSTRAINT orden_compra_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario);


--
-- Name: orden_produccion orden_produccion_id_pedido_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.orden_produccion
    ADD CONSTRAINT orden_produccion_id_pedido_fkey FOREIGN KEY (id_pedido) REFERENCES public.pedido(id_pedido);


--
-- Name: orden_produccion orden_produccion_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.orden_produccion
    ADD CONSTRAINT orden_produccion_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario);


--
-- Name: pago_cliente pago_cliente_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pago_cliente
    ADD CONSTRAINT pago_cliente_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario);


--
-- Name: pago_cliente pago_cliente_id_venta_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pago_cliente
    ADD CONSTRAINT pago_cliente_id_venta_fkey FOREIGN KEY (id_venta) REFERENCES public.venta(id_venta);


--
-- Name: pago_trabajador pago_trabajador_id_liquidacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pago_trabajador
    ADD CONSTRAINT pago_trabajador_id_liquidacion_fkey FOREIGN KEY (id_liquidacion) REFERENCES public.liquidacion_trabajador(id_liquidacion);


--
-- Name: pago_trabajador pago_trabajador_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pago_trabajador
    ADD CONSTRAINT pago_trabajador_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario);


--
-- Name: pedido pedido_id_cliente_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pedido
    ADD CONSTRAINT pedido_id_cliente_fkey FOREIGN KEY (id_cliente) REFERENCES public.cliente(id_cliente);


--
-- Name: pedido pedido_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pedido
    ADD CONSTRAINT pedido_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario);


--
-- Name: producto_variante producto_variante_id_color_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.producto_variante
    ADD CONSTRAINT producto_variante_id_color_fkey FOREIGN KEY (id_color) REFERENCES public.color(id_color);


--
-- Name: producto_variante producto_variante_id_modelo_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.producto_variante
    ADD CONSTRAINT producto_variante_id_modelo_fkey FOREIGN KEY (id_modelo) REFERENCES public.modelo(id_modelo);


--
-- Name: producto_variante producto_variante_id_talla_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.producto_variante
    ADD CONSTRAINT producto_variante_id_talla_fkey FOREIGN KEY (id_talla) REFERENCES public.talla(id_talla);


--
-- Name: proveedor_material proveedor_material_id_material_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.proveedor_material
    ADD CONSTRAINT proveedor_material_id_material_fkey FOREIGN KEY (id_material) REFERENCES public.material(id_material);


--
-- Name: proveedor_material proveedor_material_id_proveedor_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.proveedor_material
    ADD CONSTRAINT proveedor_material_id_proveedor_fkey FOREIGN KEY (id_proveedor) REFERENCES public.proveedor(id_proveedor);


--
-- Name: recepcion_compra recepcion_compra_id_orden_compra_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.recepcion_compra
    ADD CONSTRAINT recepcion_compra_id_orden_compra_fkey FOREIGN KEY (id_orden_compra) REFERENCES public.orden_compra(id_orden_compra);


--
-- Name: recepcion_compra recepcion_compra_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.recepcion_compra
    ADD CONSTRAINT recepcion_compra_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario);


--
-- Name: registro_trabajo registro_trabajo_id_etapa_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.registro_trabajo
    ADD CONSTRAINT registro_trabajo_id_etapa_fkey FOREIGN KEY (id_etapa) REFERENCES public.etapa_produccion(id_etapa);


--
-- Name: registro_trabajo registro_trabajo_id_liquidacion_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.registro_trabajo
    ADD CONSTRAINT registro_trabajo_id_liquidacion_fkey FOREIGN KEY (id_liquidacion) REFERENCES public.liquidacion_trabajador(id_liquidacion);


--
-- Name: registro_trabajo registro_trabajo_id_tarifa_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.registro_trabajo
    ADD CONSTRAINT registro_trabajo_id_tarifa_fkey FOREIGN KEY (id_tarifa) REFERENCES public.tarifa_trabajador(id_tarifa);


--
-- Name: registro_trabajo registro_trabajo_id_trabajador_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.registro_trabajo
    ADD CONSTRAINT registro_trabajo_id_trabajador_fkey FOREIGN KEY (id_trabajador) REFERENCES public.trabajador(id_trabajador);


--
-- Name: requerimiento_material_op requerimiento_material_op_id_detalle_op_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.requerimiento_material_op
    ADD CONSTRAINT requerimiento_material_op_id_detalle_op_fkey FOREIGN KEY (id_detalle_op) REFERENCES public.detalle_orden_produccion(id_detalle_op);


--
-- Name: requerimiento_material_op requerimiento_material_op_id_material_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.requerimiento_material_op
    ADD CONSTRAINT requerimiento_material_op_id_material_fkey FOREIGN KEY (id_material) REFERENCES public.material(id_material);


--
-- Name: tarifa_trabajador tarifa_trabajador_id_etapa_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tarifa_trabajador
    ADD CONSTRAINT tarifa_trabajador_id_etapa_fkey FOREIGN KEY (id_etapa) REFERENCES public.etapa_produccion(id_etapa);


--
-- Name: tarifa_trabajador tarifa_trabajador_id_modalidad_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tarifa_trabajador
    ADD CONSTRAINT tarifa_trabajador_id_modalidad_fkey FOREIGN KEY (id_modalidad) REFERENCES public.modalidad_pago(id_modalidad);


--
-- Name: tarifa_trabajador tarifa_trabajador_id_trabajador_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tarifa_trabajador
    ADD CONSTRAINT tarifa_trabajador_id_trabajador_fkey FOREIGN KEY (id_trabajador) REFERENCES public.trabajador(id_trabajador);


--
-- Name: trabajador trabajador_id_area_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.trabajador
    ADD CONSTRAINT trabajador_id_area_fkey FOREIGN KEY (id_area) REFERENCES public.area(id_area);


--
-- Name: usuario usuario_id_rol_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.usuario
    ADD CONSTRAINT usuario_id_rol_fkey FOREIGN KEY (id_rol) REFERENCES public.rol(id_rol);


--
-- Name: venta venta_id_cliente_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.venta
    ADD CONSTRAINT venta_id_cliente_fkey FOREIGN KEY (id_cliente) REFERENCES public.cliente(id_cliente);


--
-- Name: venta venta_id_pedido_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.venta
    ADD CONSTRAINT venta_id_pedido_fkey FOREIGN KEY (id_pedido) REFERENCES public.pedido(id_pedido);


--
-- Name: venta venta_id_usuario_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.venta
    ADD CONSTRAINT venta_id_usuario_fkey FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario);


--
-- PostgreSQL database dump complete
--


