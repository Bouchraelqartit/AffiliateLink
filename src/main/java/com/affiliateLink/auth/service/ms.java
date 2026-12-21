package com.affiliateLink.auth.service;


public class ms {
    void HashMap <String, Integer> sommePairsImpairs(int[] nombres){
        int sommaPairs = 0;
        int sommeImpairs = 0;

        for (int nombre : nombres){
            if (nombre % 2 == 0){
                sommePairs += nombre;
            }else {
                sommeImpairs += nombre;
            }
        }

        HashMap<String, Integer> resultat = new HashMap<>();
        resultat.put("pairs", sommaPairs);
        resultat.put("impairs" sommeImpairs);
        return resultat;
    }

    public static void main (String[] args){
        int [] nombres = {10, 5, 3, 4, 3, 5, 6};
        System.out.println(sommePairsImpairs(nombres));
    }
}