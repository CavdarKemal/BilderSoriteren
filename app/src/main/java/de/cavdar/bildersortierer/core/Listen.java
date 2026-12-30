package de.cavdar.bildersortierer.core;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Aus der Web-Vorlage übernommen (NOISE und FIRST). */
final class Listen {
    static final Set<String> NOISE = set(
            "img image images dsc dscn dscf dcim pic pics picture photo photos " +
            "foto fotos bild bilder screenshot bildschirmfoto whatsapp wa signal telegram pxl mvimg " +
            "vid video kopie copy von vom of the und and mit with " +
            "at um am pm uhr edited bearbeitet edit final neu new scan " +
            "unnamed download snapchat instagram insta facebook fb tiktok hd uhd px jpg " +
            "jpeg png webp large small medium thumb original orig portrait burst cover " +
            "selfie nr no ");

    static final Set<String> FIRST = set(
            "ada adele adriana agnes aisha alexa alexandra alice alicia alina aline aleyna " +
            "amalia amanda amber amelia amelie amina amira amy ana anastasia andrea angela " +
            "angelika angelina anika anita anja anke ann anna annabelle anne annett annette " +
            "annika antonia ariana arzu asli astrid asuman audrey aurora ava aylin ayla " +
            "ayse aysegul aysun azra bahar banu barbara beate beatrice begum belgin bella " +
            "berna beril betul bianca birgit birgul britta brigitte buket burcu busra camila " +
            "camilla canan cansu carina carla carmen carolin carolina caroline catherine cecilia celina " +
            "ceren ceyda charlotte chiara chloe christa christiane christin christina christine cigdem claire " +
            "clara claudia cora cordula corinna cornelia dagmar damla dana daniela daria defne " +
            "deborah denise derya diana dilara dilek dina doris dorothea duygu ebru ece " +
            "ecem eda edith ela elena eleonora elif elisa elisabeth elise elizabeth ella " +
            "elke ellen elsa elvira emel emilia emily emine emma erika esin esma " +
            "esra eva eveline eylul fadime fatma fatima feride figen filiz fiona franziska " +
            "frida frieda funda gabi gabriela gabriele gamze gerda gina gisela gizem giulia " +
            "gonul grace greta gudrun gul gulay gulcan gulsen gulsum hacer hale hande " +
            "hanna hannah hanife hatice havva hazal heather heide heidi heike helen helena " +
            "helene helga henriette hilal hildegard hulya ilayda ilka ilona ilse ina ines " +
            "inga inge ingrid inka ipek irem irene irina iris irmgard isabel isabell " +
            "isabella isabelle ivonne jacqueline jana jane janina janine jasmin jasmina jennifer jenny " +
            "jessica jil joanna johanna josefine josephine judith julia juliana juliane julie juliette " +
            "jutta kader karin karina karla karolina katarina katharina kathleen kathrin katja katrin " +
            "kerstin kim klara kubra lale lara larissa laura lea leah lena leni " +
            "leonie leyla lia lilli lilly lily lina linda lisa liv livia lola " +
            "lotta lotte louisa louise lucia lucie lucy luisa luise luna lydia madeleine " +
            "magda magdalena maike maja mandy manuela mara maren margarete margarita margit margot " +
            "maria mariam marie marina marion marlene marta martha martina mary mathilda matilda " +
            "maya megan melanie melek melike melina melis melisa melissa meral merve meryem " +
            "mia michaela michelle mila milena mina mira miriam mona monica monika nadia " +
            "nadine nadja nalan nancy naomi natalia natalie natascha nazan nazli nela nele " +
            "nergis neslihan nesrin nicole nida nihal nilay nilgun nilufer nina nisa nora " +
            "nour nur nuray nurcan nurten olga olivia ornella ozge ozlem patricia paula " +
            "pauline petra pia pinar polina rabia rahel ramona rana rebecca regina renate " +
            "rita romy rosa rosalie rose roxana ruth sabine sabrina samira sandra sara " +
            "sarah saskia seda selda selen selin selina selma sema semra senem serap " +
            "sevda sevgi sevil sevim sibel sibylle silke silvia simge simone sina sinem " +
            "sofia sofie songul sonja sophia sophie stefanie stella stephanie sude sultan sumeyye " +
            "susan susanne suzan svenja svetlana sylvia tamara tanja tatjana teresa thea theresa " +
            "tina tugba tulay tulin ulla ulrike ursula ute valentina valeria vanessa vera " +
            "verena veronika victoria viktoria viola vivien waltraud wiebke yagmur yasemin yasmin yeliz " +
            "yesim yildiz yvonne zehra zeliha zeynep zoe zuhal zuleyha ");

    private static Set<String> set(String words) {
        return new HashSet<>(Arrays.asList(words.trim().split("\\s+")));
    }

    private Listen() {}
}
