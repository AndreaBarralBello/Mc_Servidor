package com.example.mc_servidor;

import android.graphics.Bitmap;
import android.os.Bundle;
import android.util.Log;
import android.util.LruCache;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.android.volley.Request;
import com.android.volley.Response;
import com.android.volley.VolleyError;
import com.android.volley.toolbox.ImageRequest;
import com.android.volley.toolbox.JsonArrayRequest;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ProductosFragment extends Fragment {

    private static final String TAG = "ProductosFragment";
    private RecyclerView rvProductos;
    private List<Producto> listaProductos = new ArrayList<>();
    private ProductosAdapter adapter;
    private LruCache<String, Bitmap> imageCache;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View vista = inflater.inflate(R.layout.fragment_productos, container, false);

        // Inicializamos la caché para las imágenes
        int maxMemory = (int) (Runtime.getRuntime().maxMemory() / 1024);
        int cacheSize = maxMemory / 8;
        imageCache = new LruCache<String, Bitmap>(cacheSize) {
            @Override
            protected int sizeOf(String key, Bitmap bitmap) {
                return bitmap.getByteCount() / 1024;
            }
        };

        rvProductos = vista.findViewById(R.id.rvProductos);
        Button btnIrAPedido = vista.findViewById(R.id.btnIrAPedido);

        rvProductos.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new ProductosAdapter();
        rvProductos.setAdapter(adapter);

        cargarProductosConVolley();

        // BOTÓN PARA IR AL PEDIDO
        btnIrAPedido.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Bundle args = new Bundle();
                // IMPORTANTE: Enviamos "" en vez de null para que Navigation no explote
                args.putString("id_pedido", "");
                args.putFloat("importe_total", 0.0f);

                NavController nav = NavHostFragment.findNavController(ProductosFragment.this);
                nav.navigate(R.id.action_global_pedido, args);
            }
        });

        return vista;
    }

    private void cargarProductosConVolley() {
        JsonArrayRequest peticion = new JsonArrayRequest(
                Request.Method.GET,
                ConfiguracionAPI.URL_PRODUCTOS,
                null,
                new Response.Listener<JSONArray>() {
                    @Override
                    public void onResponse(JSONArray response) {
                        listaProductos.clear();
                        try {
                            for (int i = 0; i < response.length(); i++) {
                                JSONObject prod = response.getJSONObject(i);
                                String nombre = prod.optString("nombre", "?");
                                double precio = prod.optDouble("precio", 0.0);
                                String imagen = prod.optString("imagen", "");

                                listaProductos.add(new Producto(nombre, precio, imagen));
                            }
                        } catch (Exception e) {
                            Log.e(TAG, "Error parseando productos", e);
                        }
                        adapter.notifyDataSetChanged();
                    }
                },
                new Response.ErrorListener() {
                    @Override
                    public void onErrorResponse(VolleyError error) {
                        Log.e(TAG, "Error Volley productos: " + error.toString());
                    }
                }
        );
        peticion.setTag(TAG);
        ConfiguracionAPI.getCola(requireContext()).add(peticion);
    }

    private static class Producto {
        String nombre;
        double precio;
        String imagenUrl;

        Producto(String nombre, double precio, String imagenUrl) {
            this.nombre = nombre;
            this.precio = precio;
            this.imagenUrl = imagenUrl;
        }
    }

    private class ProductosAdapter extends RecyclerView.Adapter<ProductosAdapter.ProductoViewHolder> {

        @NonNull
        @Override
        public ProductoViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View itemView = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_producto, parent, false);
            return new ProductoViewHolder(itemView);
        }

        @Override
        public void onBindViewHolder(@NonNull ProductoViewHolder holder, int position) {
            final Producto prod = listaProductos.get(position);

            holder.tvNombre.setText(prod.nombre);
            holder.tvPrecio.setText(String.format(Locale.getDefault(), "%.2f €", prod.precio));

            if (prod.imagenUrl != null && !prod.imagenUrl.isEmpty()) {
                cargarImagenConVolley(prod.imagenUrl, holder.imgProducto);
            } else {
                holder.imgProducto.setImageResource(android.R.drawable.ic_menu_gallery);
            }

            // --- GUARDAR EN SQLITE AL HACER CLIC ---
            holder.itemView.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    BaseDatosPedido bd = new BaseDatosPedido(requireContext());
                    boolean guardado = bd.insertarProducto(prod.nombre, prod.precio, "");
                    if (guardado) {
                        Toast.makeText(getContext(), "Añadido: " + prod.nombre, Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

        @Override
        public int getItemCount() {
            return listaProductos.size();
        }

        class ProductoViewHolder extends RecyclerView.ViewHolder {
            ImageView imgProducto;
            TextView tvNombre, tvPrecio;

            ProductoViewHolder(View itemView) {
                super(itemView);
                imgProducto = itemView.findViewById(R.id.imgProducto);
                tvNombre = itemView.findViewById(R.id.tvNombreProd);
                tvPrecio = itemView.findViewById(R.id.tvPrecioProd);
            }
        }
    }

    private void cargarImagenConVolley(final String url, final ImageView imageView) {
        Bitmap bitmapCacheado = imageCache.get(url);
        if (bitmapCacheado != null) {
            imageView.setImageBitmap(bitmapCacheado);
            return;
        }
        imageView.setImageResource(android.R.drawable.ic_menu_gallery);

        ImageRequest request = new ImageRequest(
                url,
                new Response.Listener<Bitmap>() {
                    @Override
                    public void onResponse(Bitmap response) {
                        imageCache.put(url, response);
                        imageView.setImageBitmap(response);
                    }
                },
                0, 0, ImageView.ScaleType.CENTER_CROP, Bitmap.Config.ARGB_8888,
                new Response.ErrorListener() {
                    @Override
                    public void onErrorResponse(VolleyError error) {
                        imageView.setImageResource(android.R.drawable.ic_menu_close_clear_cancel);
                    }
                }
        );
        request.setTag(TAG);
        ConfiguracionAPI.getCola(requireContext()).add(request);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (getContext() != null) {
            ConfiguracionAPI.getCola(getContext()).cancelAll(TAG);
        }
    }
}