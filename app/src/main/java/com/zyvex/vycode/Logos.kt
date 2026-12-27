package com.zyvex.vycode

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.SvgDecoder
import java.io.File

// ekstensi:logo
private val byExtension = ("html:html5,htm:html5,css:css3,scss:sass,sass:sass,less:less,styl:stylus," +
    "js:javascript,mjs:javascript,cjs:javascript,ts:typescript,mts:typescript,jsx:react,tsx:react,vue:vuejs,svelte:svelte,astro:astro," +
    "kt:kotlin,kts:kotlin,java:java,jar:java,class:java,gradle:gradle,groovy:groovy,scala:scala,clj:clojure,cljs:clojurescript," +
    "py:python,pyw:python,ipynb:jupyter,rb:ruby,erb:ruby,php:php,pl:perl,pm:perl,lua:lua,r:r,jl:julia," +
    "c:c,h:c,cpp:cplusplus,cc:cplusplus,cxx:cplusplus,hpp:cplusplus,cs:csharp,fs:fsharp,m:objectivec,swift:swift,dart:dart," +
    "go:go,rs:rust,zig:zig,nim:nim,cr:crystal,d:d3js,f:fortran,f90:fortran,asm:labview,ex:elixir,exs:elixir,erl:erlang,hs:haskell," +
    "ml:ocaml,elm:elm,purs:purescript,coffee:coffeescript,sh:bash,bash:bash,zsh:zsh,ps1:powershell,vim:vim," +
    "sql:azuresqldatabase,db:sqlite,sqlite:sqlite,prisma:prisma,graphql:graphql,gql:graphql," +
    "json:json,xml:xml,yml:yaml,yaml:yaml,md:markdown,mdx:markdown,tex:latex,sol:solidity,tf:terraform,proto:grpc," +
    "wasm:wasm,cmake:cmake,twig:symfony,hbs:handlebars,pug:pug,sv:vuejs,apk:android,exe:windows8,deb:debian")
    .split(",").associate { it.substringBefore(':') to it.substringAfter(':') }

private val byName = mapOf("dockerfile" to "docker", "docker-compose.yml" to "docker", "package.json" to "nodejs",
    "package-lock.json" to "npm", ".gitignore" to "git", ".gitattributes" to "git", "cmakelists.txt" to "cmake",
    "vite.config.js" to "vitejs", "vite.config.ts" to "vitejs", "tailwind.config.js" to "tailwindcss", "next.config.js" to "nextjs",
    "composer.json" to "composer", "cargo.toml" to "rust", "go.mod" to "go", "nginx.conf" to "nginx")

private var loader: ImageLoader? = null
private var icons: Set<String>? = null
private var darkIcons: Set<String> = emptySet()

@Composable
fun FileLogo(f: File, size: Int) {
    val ctx = LocalContext.current.applicationContext
    val images = loader ?: ImageLoader.Builder(ctx).components { add(SvgDecoder.Factory()) }.build().also { loader = it }
    val known = icons ?: ctx.assets.list("icons").orEmpty().map { it.removeSuffix(".svg") }.toSet().also {
        icons = it
        darkIcons = ctx.assets.open("icons/dark.txt").bufferedReader().readLines().toSet()
    }
    val ext = f.extension.lowercase()
    val shape = Modifier.size(size.dp).clip(RoundedCornerShape(4.dp))
    // Berkas gambar tampil sebagai pratinjau isinya
    if (ext in listOf("svg", "png", "jpg", "jpeg", "gif", "webp")) return AsyncImage(f, f.name, images, shape)
    val logo = byName[f.name.lowercase()] ?: byExtension[ext]
    if (logo == null || logo !in known) return Ic(Icons.Outlined.Description, Orange, size)
    AsyncImage("file:///android_asset/icons/$logo.svg", logo, images, shape.background(if (logo in darkIcons) Color.White else Color.Transparent))
}
