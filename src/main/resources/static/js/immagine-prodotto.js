export function immagineProdotto(riferimento, classe, nome = "", caricamento = "lazy") {
    const riquadro = document.createElement("div");
    riquadro.className = classe;
    const sostituto = document.createElement("span");
    sostituto.textContent = "A";
    sostituto.setAttribute("aria-hidden", "true");
    riquadro.append(sostituto);
    if (!riferimento) return riquadro;

    let url;
    try {
        url = new URL(riferimento, window.location.origin);
    } catch {
        return riquadro;
    }
    if (!["http:", "https:"].includes(url.protocol)) return riquadro;
    const foto = document.createElement("img");
    foto.alt = nome;
    foto.loading = caricamento;
    foto.addEventListener("load", () => { sostituto.hidden = true; });
    foto.addEventListener("error", () => { foto.remove(); });
    foto.src = url.href;
    riquadro.append(foto);
    return riquadro;
}
