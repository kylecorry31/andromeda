package com.kylecorry.andromeda.geojson

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonSerializationContext
import com.google.gson.JsonSerializer
import com.google.gson.ToNumberPolicy
import com.google.gson.TypeAdapter
import com.google.gson.TypeAdapterFactory
import com.google.gson.reflect.TypeToken
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonWriter
import java.io.InputStream
import java.io.OutputStream
import java.lang.reflect.Type

object GeoJsonConvert {

    private const val FIELD_TYPE = "type"

    private val gson = GsonBuilder()
        .registerTypeAdapter(GeoJsonObject::class.java, GeoJsonObjectAdapter())
        .registerTypeAdapter(GeoJsonGeometry::class.java, GeoJsonObjectAdapter())
        .registerTypeAdapter(GeoJsonPosition::class.java, GeoJsonPositionAdapter())
        .registerTypeAdapter(GeoJsonBoundingBox::class.java, GeoJsonBoundingBoxAdapter())
        .registerTypeAdapterFactory(GeoJsonFeatureAdapterFactory())
        .setObjectToNumberStrategy(ToNumberPolicy.LONG_OR_DOUBLE)
        .create()

    fun fromJson(stream: InputStream): GeoJsonObject? {
        val reader = gson.newJsonReader(stream.bufferedReader())
        try {
           return gson.fromJson(reader, GeoJsonObject::class.java)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return null
    }

    fun toJson(obj: GeoJsonObject): String {
        return gson.toJson(obj)
    }

    fun toJson(obj: GeoJsonObject, stream: OutputStream) {
        val writer = stream.bufferedWriter()
        gson.toJson(obj, writer)
        writer.flush()
    }

    private class GeoJsonObjectAdapter : JsonDeserializer<GeoJsonObject> {
        override fun deserialize(
            json: JsonElement,
            typeOfT: Type,
            context: JsonDeserializationContext
        ): GeoJsonObject {
            val obj = json.asJsonObject
            val type = obj.get(FIELD_TYPE)?.asString ?: throw JsonParseException("Missing type")

            return when (type) {
                GeoJsonFeature.TYPE -> context.deserialize<GeoJsonFeature>(
                    json,
                    GeoJsonFeature::class.java
                )

                GeoJsonFeatureCollection.TYPE -> context.deserialize<GeoJsonFeatureCollection>(
                    json,
                    GeoJsonFeatureCollection::class.java
                )

                GeoJsonPoint.TYPE -> context.deserialize<GeoJsonPoint>(
                    json,
                    GeoJsonPoint::class.java
                )

                GeoJsonLineString.TYPE -> context.deserialize<GeoJsonLineString>(
                    json,
                    GeoJsonLineString::class.java
                )

                GeoJsonPolygon.TYPE -> context.deserialize<GeoJsonPolygon>(
                    json,
                    GeoJsonPolygon::class.java
                )

                GeoJsonMultiPoint.TYPE -> context.deserialize<GeoJsonMultiPoint>(
                    json,
                    GeoJsonMultiPoint::class.java
                )

                GeoJsonMultiLineString.TYPE -> context.deserialize<GeoJsonMultiLineString>(
                    json,
                    GeoJsonMultiLineString::class.java
                )

                GeoJsonMultiPolygon.TYPE -> context.deserialize<GeoJsonMultiPolygon>(
                    json,
                    GeoJsonMultiPolygon::class.java
                )

                GeoJsonGeometryCollection.TYPE -> context.deserialize<GeoJsonGeometryCollection>(
                    json,
                    GeoJsonGeometryCollection::class.java
                )

                else -> throw JsonParseException("Unknown GeoJSON type: $type")
            }
        }
    }

    private class GeoJsonFeatureAdapterFactory : TypeAdapterFactory {
        @Suppress("UNCHECKED_CAST")
        override fun <T> create(gson: Gson, type: TypeToken<T>): TypeAdapter<T>? {
            if (type.rawType != GeoJsonFeature::class.java) {
                return null
            }
            val reader = gson.getDelegateAdapter(this, TypeToken.get(GeoJsonFeature::class.java))
            return GeoJsonFeatureAdapter(gson, reader) as TypeAdapter<T>
        }
    }

    private class GeoJsonFeatureAdapter(
        private val gson: Gson,
        private val reader: TypeAdapter<GeoJsonFeature>
    ) : TypeAdapter<GeoJsonFeature>() {

        override fun read(input: JsonReader): GeoJsonFeature? {
            return reader.read(input)
        }

        override fun write(out: JsonWriter, value: GeoJsonFeature?) {
            if (value == null) {
                out.nullValue()
                return
            }

            out.beginObject()
            out.name(FIELD_TYPE).value(GeoJsonFeature.TYPE)

            value.boundingBox?.let {
                out.name(GeoJsonFeature.FIELD_BBOX)
                gson.toJson(it, GeoJsonBoundingBox::class.java, out)
            }

            value.id?.let {
                out.name(GeoJsonFeature.FIELD_ID)
                gson.toJson(it, it.javaClass, out)
            }

            // Always add these fields even if null
            out.name(GeoJsonFeature.FIELD_GEOMETRY)
            if (value.geometry == null) {
                writeNull(out)
            } else {
                gson.toJson(value.geometry, value.geometry.javaClass, out)
            }

            out.name(GeoJsonFeature.FIELD_PROPERTIES)
            if (value.properties == null) {
                writeNull(out)
            } else {
                // WHY: Gson.toJson would turn null writing back off, so the adapter is used directly
                val adapter = gson.getAdapter(object : TypeToken<Map<String, Any?>>() {})
                writeWithNulls(out) { adapter.write(out, value.properties) }
            }

            out.endObject()
        }

        private fun writeNull(out: JsonWriter) {
            writeWithNulls(out) { out.nullValue() }
        }

        private fun writeWithNulls(out: JsonWriter, write: () -> Unit) {
            val serializeNulls = out.serializeNulls
            out.serializeNulls = true
            write()
            out.serializeNulls = serializeNulls
        }
    }

    private class GeoJsonPositionAdapter : JsonDeserializer<GeoJsonPosition>,
        JsonSerializer<GeoJsonPosition> {
        override fun deserialize(
            json: JsonElement,
            typeOfT: Type,
            context: JsonDeserializationContext
        ): GeoJsonPosition {
            val array = json.asJsonArray
            val x = array[0].asDouble
            val y = array[1].asDouble
            val z = if (array.size() > 2) array[2].asDouble else null
            return GeoJsonPosition(x, y, z)
        }

        override fun serialize(
            src: GeoJsonPosition,
            typeOfSrc: Type,
            context: JsonSerializationContext
        ): JsonElement {
            val array = JsonArray()
            array.add(src.x)
            array.add(src.y)
            if (src.z != null) {
                array.add(src.z)
            }
            return array
        }
    }

    private class GeoJsonBoundingBoxAdapter : JsonDeserializer<GeoJsonBoundingBox>,
        JsonSerializer<GeoJsonBoundingBox> {
        override fun deserialize(
            json: JsonElement,
            typeOfT: Type,
            context: JsonDeserializationContext
        ): GeoJsonBoundingBox {
            val array = json.asJsonArray
            val west = array[0].asDouble
            val south = array[1].asDouble
            val east = if (array.size() == 6) array[3].asDouble else array[2].asDouble
            val north = if (array.size() == 6) array[4].asDouble else array[3].asDouble
            val minZ = if (array.size() == 6) array[2].asDouble else null
            val maxZ = if (array.size() == 6) array[5].asDouble else null
            return GeoJsonBoundingBox(west, south, east, north, minZ, maxZ)
        }

        override fun serialize(
            src: GeoJsonBoundingBox,
            typeOfSrc: Type,
            context: JsonSerializationContext
        ): JsonElement {
            val array = JsonArray()
            array.add(src.west)
            array.add(src.south)
            // WHY: GeoJSON boxes have an altitude range or no altitude at all
            val hasAltitude = src.minZ != null && src.maxZ != null
            if (hasAltitude) {
                array.add(src.minZ)
            }
            array.add(src.east)
            array.add(src.north)
            if (hasAltitude) {
                array.add(src.maxZ)
            }
            return array
        }
    }

}
