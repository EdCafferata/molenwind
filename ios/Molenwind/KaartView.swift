import SwiftUI
import MapKit

/// Toeristenstand: alle windmolens op de kaart, geclusterd bij uitzoomen.
struct KaartView: View {
    @Environment(MolenStore.self) private var store
    @State private var geselecteerd: Molen?

    var body: some View {
        NavigationStack {
            MolenKaart(molens: store.molens.filter(\.isWindmolen)) { geselecteerd = $0 }
                .ignoresSafeArea(edges: .bottom)
                .navigationTitle("Ontdek molens")
                .navigationBarTitleDisplayMode(.inline)
                .sheet(item: $geselecteerd) {
                    // Opent hoog (92% van het scherm) zodat foto en gegevens direct in beeld zijn; omhoog vegen = volledig.
                    MolenDetailView(molen: $0)
                        .presentationDetents([.fraction(0.92), .large])
                        .presentationDragIndicator(.visible)
                }
                .onAppear {
                    // Debug: `-toonMolen <TBGC-nummer>` opent direct een molenpagina.
                    if let id = UserDefaults.standard.string(forKey: "toonMolen"), geselecteerd == nil {
                        geselecteerd = store.molens.first { $0.id == id }
                    }
                }
        }
    }
}

/// MKMapView-wrapper: SwiftUI's Map kent (nog) geen clustering, MKMapView wel.
struct MolenKaart: UIViewRepresentable {
    let molens: [Molen]
    let tik: (Molen) -> Void

    final class Pin: NSObject, MKAnnotation {
        let molen: Molen
        var coordinate: CLLocationCoordinate2D { molen.coordinate }
        var title: String? { molen.naam }
        init(_ m: Molen) { molen = m }
    }

    func makeCoordinator() -> Coordinator { Coordinator(tik: tik) }

    func makeUIView(context: Context) -> MKMapView {
        let kaart = MKMapView()
        kaart.delegate = context.coordinator
        kaart.showsUserLocation = true
        kaart.showsCompass = true
        kaart.pointOfInterestFilter = .excludingAll
        kaart.register(MKMarkerAnnotationView.self, forAnnotationViewWithReuseIdentifier: "molen")
        kaart.register(MKMarkerAnnotationView.self, forAnnotationViewWithReuseIdentifier: MKMapViewDefaultClusterAnnotationViewReuseIdentifier)
        kaart.setRegion(MKCoordinateRegion(center: .init(latitude: 52.2, longitude: 5.3),
                                           span: .init(latitudeDelta: 3.4, longitudeDelta: 3.4)), animated: false)
        let pins = molens.map(Pin.init)
        kaart.addAnnotations(pins)
        context.coordinator.start(kaart: kaart, pins: pins)
        return kaart
    }

    func updateUIView(_ kaart: MKMapView, context: Context) {}

    final class Coordinator: NSObject, MKMapViewDelegate, CLLocationManagerDelegate {
        let tik: (Molen) -> Void
        private let locatie = CLLocationManager()
        private weak var kaart: MKMapView?
        private var pins: [Pin] = []
        private var gestartOp = Date()
        private var ingezoomd = false

        /// Hoeveel molens we bij het inzoomen in beeld willen hebben, en na hoeveel seconden.
        private let aantalDichtbij = 5
        private let wachtTijd: TimeInterval = 2.5

        init(tik: @escaping (Molen) -> Void) { self.tik = tik }

        /// Toon eerst heel Nederland; zodra de locatie bekend is (en na een paar seconden) inzoomen op de
        /// dichtstbijzijnde molens.
        func start(kaart: MKMapView, pins: [Pin]) {
            self.kaart = kaart
            self.pins = pins
            gestartOp = .now
            locatie.delegate = self
            locatie.desiredAccuracy = kCLLocationAccuracyHundredMeters
            switch locatie.authorizationStatus {
            case .notDetermined: locatie.requestWhenInUseAuthorization()
            case .authorizedWhenInUse, .authorizedAlways: locatie.requestLocation()
            default: break   // geen toestemming: blijf op het Nederland-overzicht
            }
        }

        func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
            if manager.authorizationStatus == .authorizedWhenInUse || manager.authorizationStatus == .authorizedAlways {
                manager.requestLocation()
            }
        }

        func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
            guard !ingezoomd, let plek = locations.last else { return }
            ingezoomd = true
            let wacht = max(0, wachtTijd - Date().timeIntervalSince(gestartOp))
            DispatchQueue.main.asyncAfter(deadline: .now() + wacht) { [weak self] in
                self?.zoomNaarDichtbij(plek)
            }
        }

        func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
            // Geen locatie: overzicht laten staan.
        }

        private func zoomNaarDichtbij(_ plek: CLLocation) {
            guard let kaart else { return }
            let dichtbij = pins
                .map { ($0, plek.distance(from: CLLocation(latitude: $0.molen.lat, longitude: $0.molen.lon))) }
                .sorted { $0.1 < $1.1 }
                .prefix(aantalDichtbij)
            guard !dichtbij.isEmpty else { return }

            // Rechthoek om de gebruiker en de dichtstbijzijnde molens, met wat marge.
            var rect = MKMapRect(origin: MKMapPoint(plek.coordinate), size: MKMapSize(width: 0, height: 0))
            for (pin, _) in dichtbij {
                rect = rect.union(MKMapRect(origin: MKMapPoint(pin.coordinate), size: MKMapSize(width: 0, height: 0)))
            }
            kaart.setVisibleMapRect(rect,
                                    edgePadding: UIEdgeInsets(top: 90, left: 50, bottom: 140, right: 50),
                                    animated: true)
        }

        func mapView(_ kaart: MKMapView, viewFor annotation: MKAnnotation) -> MKAnnotationView? {
            if let cluster = annotation as? MKClusterAnnotation {
                let v = kaart.dequeueReusableAnnotationView(withIdentifier: MKMapViewDefaultClusterAnnotationViewReuseIdentifier,
                                                             for: cluster) as! MKMarkerAnnotationView
                v.markerTintColor = .systemOrange
                v.glyphText = "\(cluster.memberAnnotations.count)"
                return v
            }
            guard annotation is Pin else { return nil }
            let v = kaart.dequeueReusableAnnotationView(withIdentifier: "molen", for: annotation) as! MKMarkerAnnotationView
            v.clusteringIdentifier = "molens"
            v.markerTintColor = .systemOrange
            v.glyphImage = UIImage(systemName: "fanblades.fill")
            v.titleVisibility = .adaptive
            return v
        }

        func mapView(_ kaart: MKMapView, didSelect annotation: MKAnnotation) {
            if let cluster = annotation as? MKClusterAnnotation {
                // Inzoomen op het cluster.
                kaart.showAnnotations(cluster.memberAnnotations, animated: true)
                kaart.deselectAnnotation(cluster, animated: false)
            } else if let pin = annotation as? Pin {
                tik(pin.molen)
                kaart.deselectAnnotation(pin, animated: false)
            }
        }
    }
}

struct MolenDetailView: View {
    @Environment(MolenStore.self) private var store
    @Environment(\.dismiss) private var dismiss
    let molen: Molen
    @State private var vandaag: [WindMoment] = []

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    if let url = molen.fotoURL {
                        AsyncImage(url: url) { img in
                            img.resizable().scaledToFill()
                        } placeholder: { Color.secondary.opacity(0.15) }
                        .frame(height: 220).clipped()
                        .clipShape(.rect(cornerRadius: 14))
                        Text("Foto: \(molen.fotograaf), CC-BY-SA")
                            .font(.caption2).foregroundStyle(.secondary)
                        // Rijksmonument-pagina van deze molen (RCE, bron van de foto); linktekst = domein + pad.
                        if let monumentURL = molen.monumentURL {
                            BronLink(url: monumentURL)
                        }
                    }

                    Text(molen.naam).font(.title2.bold())
                    Text(molen.plaats).foregroundStyle(.secondary)

                    Grid(alignment: .leading, verticalSpacing: 6) {
                        rij("Type", molen.type)
                        rij("Functie", molen.functieLokaal)
                        if !molen.bouwjaar.isEmpty, molen.bouwjaar != "onbekend" { rij("Bouwjaar", molen.bouwjaar) }
                    }

                    if let dag = draaidag {
                        Label(dag.tekst, systemImage: dag.goed ? "fanblades.fill" : "wind")
                            .padding()
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background((dag.goed ? Color.green : Color.gray).opacity(0.15), in: .rect(cornerRadius: 12))
                    }

                    OpeningstijdenBlok(molen: molen)

                    // Naast elkaar als het past, anders onder elkaar (langere vertalingen).
                    ViewThatFits(in: .horizontal) {
                        HStack { knoppen }
                        VStack(alignment: .leading) { knoppen }
                    }
                    Button {
                        store.mijnMolenID = molen.id
                    } label: {
                        if store.mijnMolenID == molen.id {
                            Label("Dit is mijn molen", systemImage: "checkmark")
                        } else {
                            Label("Maak dit mijn molen", systemImage: "star")
                        }
                    }
                    .buttonStyle(.borderedProminent)
                    .disabled(store.mijnMolenID == molen.id)
                }
                .padding()
            }
            // Zwevende sluitknop rechtsboven (geen navigatiebalk, zodat alles in beeld blijft).
            .overlay(alignment: .topTrailing) {
                Button { dismiss() } label: {
                    Image(systemName: "xmark")
                        .font(.headline)
                        .foregroundStyle(.white)
                        .frame(width: 36, height: 36)
                        .background(.black.opacity(0.55), in: .circle)
                }
                .accessibilityLabel("Sluit")
                .padding(.top, 24).padding(.trailing, 26)
            }
            .task { vandaag = (try? await WindService.haal(lat: molen.lat, lon: molen.lon).verwachting) ?? [] }
        }
    }

    /// "Goede draaidag" als er vandaag of morgen overdag (9–17 u) minstens 3 uur maalweer is.
    private var draaidag: (goed: Bool, tekst: String)? {
        guard !vandaag.isEmpty else { return nil }
        let cal = Calendar.current
        let overdag = vandaag
            .filter { (9...17).contains(cal.component(.hour, from: $0.tijd)) }
            .prefix(9)
        let goed = overdag.filter { Maalweer.oordeel($0) == .maalweer }.count
        return goed >= 3
            ? (true, String(localized: "Goede draaidag: genoeg wind om te malen. Of hij draait, hangt af van de molenaar."))
            : (false, String(localized: "Weinig kans dat hij draait: te weinig of te veel wind."))
    }

    @ViewBuilder private var knoppen: some View {
        if let url = molen.websiteURL {
            Link(destination: url) { Label("Website", systemImage: "globe").fixedSize() }
                .buttonStyle(.bordered)
        }
        if let url = molen.infoURL {
            Link(destination: url) { Label("allemolens.nl", systemImage: "safari").fixedSize() }
                .buttonStyle(.bordered)
        }
        Button { route() } label: { Label("Route", systemImage: "car").fixedSize() }
            .buttonStyle(.bordered)
    }

    private func rij(_ k: LocalizedStringKey, _ v: String) -> some View {
        GridRow {
            Text(k).foregroundStyle(.secondary)
            Text(v)
        }
    }

    private func route() {
        let item = MKMapItem(placemark: MKPlacemark(coordinate: molen.coordinate))
        item.name = molen.naam
        item.openInMaps()
    }
}

/// Openingstijden uit OpenStreetMap, met "nu open/gesloten" als de tijden te lezen zijn.
struct OpeningstijdenBlok: View {
    let molen: Molen

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Label("Openingstijden", systemImage: "clock").font(.headline)
                Spacer()
                if let tijden = molen.openingstijden, let open = tijden.isOpen() {
                    Text(open ? "Nu open" : "Nu gesloten")
                        .font(.caption.bold())
                        .padding(.horizontal, 10).padding(.vertical, 4)
                        .background((open ? Color.green : Color.secondary).opacity(0.25), in: .capsule)
                }
            }
            if let tijden = molen.openingstijden {
                ForEach(tijden.leesbareRegels(), id: \.self) { Text($0).monospacedDigit() }
                if let opm = tijden.opmerking {
                    Text(opm).font(.caption).foregroundStyle(.secondary)
                }
                Text("Bron: OpenStreetMap. Controleer bij twijfel de website van de molen.")
                    .font(.caption2).foregroundStyle(.secondary)
                BronLink(url: URL(string: "https://www.openstreetmap.org/copyright")!)
            } else {
                Text("Nog onbekend voor deze molen.")
                    .foregroundStyle(.secondary)
            }
            // Bekijk/verbeter deze molen op OpenStreetMap (linktekst = domein + pad, dus niet vertaald).
            if let osmURL = molen.osmURL {
                BronLink(url: osmURL)
            }
            Text("Als de molen draait, is de molenaar aanwezig. Je kunt dan vragen of je de molen kunt bezoeken.")
                .font(.caption).foregroundStyle(.secondary)
        }
        .padding()
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(.thinMaterial, in: .rect(cornerRadius: 12))
    }
}
