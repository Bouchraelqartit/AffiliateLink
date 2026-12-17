package com.affiliateLink.affiliate;

import com.affiliateLink.auth.entity.Role;
import com.affiliateLink.auth.entity.UserAccount;
import com.affiliateLink.auth.repository.UserAccountRepository;
import com.affiliateLink.offer.entity.PayoutModel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.docker.compose.enabled=false", "spring.jpa.show-sql=false",
        "app.affiliate.postback.max-per-minute=1000"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(AffiliateWorkflowIT.Database.class)
class AffiliateWorkflowIT {
    private static final String PASSWORD = "Demo-workflow-password-123!";
    @Autowired MockMvc mvc;
    @Autowired JsonMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserAccountRepository accounts;
    @Autowired PasswordEncoder encoder;
    String admin;

    @TestConfiguration(proxyBeanMethods = false)
    static class Database {
        @Bean @ServiceConnection
        @ConditionalOnProperty(name="affiliate.test.external-db", havingValue="false", matchIfMissing=true)
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:16");
        }
    }

    private record Actor(Long profileId, String token) { }
    private record Campaign(Long id, Long offerId) { }

    @BeforeEach void administrator() throws Exception {
        String email = "admin." + UUID.randomUUID() + "@example.test";
        accounts.saveAndFlush(new UserAccount(email, encoder.encode(PASSWORD), Role.ADMIN, null));
        admin = login(email);
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }
    private String login(String email) throws Exception {
        return body(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email",email,"password",PASSWORD))))
                .andExpect(status().isOk())).get("accessToken").asText();
    }
    private Actor actor(String role, boolean active) throws Exception {
        String email=role+"."+UUID.randomUUID()+"@example.test";
        Map<String,Object> request=new HashMap<>(Map.of("email",email,"password",PASSWORD));
        if(role.equals("advertiser")) request.putAll(Map.of("companyName","Marque test","sector","BEAUTY","website","https://example.test"));
        else request.putAll(Map.of("firstName","Amine","lastName","Demo","niche","BEAUTY","bio","Test","country","MA"));
        Long profileId=body(mvc.perform(post("/api/auth/register/"+role).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(request))).andExpect(status().isCreated())).get("profileId").asLong();
        if(active) profile(profileId,"ACTIVE");
        return new Actor(profileId,login(email));
    }
    private void profile(Long id,String state) throws Exception {
        mvc.perform(patch("/api/admin/profiles/"+id+"/status").header("Authorization","Bearer "+admin)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("status",state))))
                .andExpect(status().isNoContent());
    }
    private Campaign campaign(Actor owner,PayoutModel model,String budget,String payout) throws Exception {
        Long offerId=body(mvc.perform(post("/api/offres").header("Authorization","Bearer "+owner.token())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of(
                        "title","Offre "+UUID.randomUUID(),"description","Test du brief","landingUrl","https://example.test/offer",
                        "niche","BEAUTY","tags",List.of("test"))))).andExpect(status().isCreated())).get("id").asLong();
        return campaignForOffer(owner,offerId,model,budget,payout);
    }
    private Campaign campaignForOffer(Actor owner,Long offerId,PayoutModel model,String budget,String payout) throws Exception {
        Long id=body(mvc.perform(post("/api/offres/"+offerId+"/campaigns").header("Authorization","Bearer "+owner.token())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of(
                        "name","Campagne "+UUID.randomUUID(),"startDate",LocalDate.now().toString(),
                        "endDate",LocalDate.now().plusDays(30).toString(),"budget",new BigDecimal(budget),
                        "payoutModel",model.name(),"payoutValue",new BigDecimal(payout)))))
                .andExpect(status().isCreated())).get("id").asLong();
        changeCampaign(owner,id,"ACTIVE");
        return new Campaign(id,offerId);
    }
    private void changeCampaign(Actor owner,Long id,String state) throws Exception {
        mvc.perform(patch("/api/campaigns/"+id+"/status").header("Authorization","Bearer "+owner.token())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("status",state))))
                .andExpect(status().isNoContent());
    }
    private JsonNode join(Actor publisher,Campaign campaign) throws Exception {
        return body(mvc.perform(post("/api/v1/campaigns/"+campaign.id()+"/participations")
                .header("Authorization","Bearer "+publisher.token())).andExpect(status().isCreated()));
    }
    private UUID click(String code,String ip) throws Exception {
        String location=mvc.perform(get("/r/"+code).with(r -> {r.setRemoteAddr(ip);return r;}))
                .andExpect(status().isFound()).andReturn().getResponse().getHeader("Location");
        assertThat(location).startsWith("https://example.test/offer?aff_click_id=");
        return UUID.fromString(location.substring(location.indexOf("aff_click_id=")+13));
    }
    private ResultActions postback(Actor advertiser,UUID click,String order,String type,BigDecimal saleAmount) throws Exception {
        Map<String,Object> request=new HashMap<>(Map.of("clickId",click.toString(),"orderId",order,"type",type));
        if(saleAmount!=null)request.put("saleAmount",saleAmount);
        return mvc.perform(post("/api/v1/postbacks").header("Authorization","Bearer "+advertiser.token())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(request)));
    }
    private Long sale(Actor owner,UUID click,String order) throws Exception {
        Long conversionId=body(postback(owner,click,order,"SALE",null).andExpect(status().isCreated())).get("id").asLong();
        return jdbc.queryForObject("select id from affiliate_commissions where conversion_id = ?",Long.class,conversionId);
    }
    private ResultActions decide(Actor owner,Long id,String action,String content) throws Exception {
        var request=patch("/api/v1/commissions/"+id+"/"+action).header("Authorization","Bearer "+owner.token());
        if(content!=null)request.contentType(MediaType.APPLICATION_JSON).content(content);
        return mvc.perform(request);
    }
    private BigDecimal committed(Long campaignId) {
        return jdbc.queryForObject("""
                select coalesce(sum(c.amount),0) from affiliate_commissions c
                join affiliate_clicks cl on cl.id=c.click_id
                join affiliate_participations p on p.id=cl.participation_id
                where p.campaign_id=? and c.status <> 'REFUSEE'
                """,BigDecimal.class,campaignId);
    }
    private int count(String table,Long campaignId) {
        String query=switch(table){
            case "affiliate_clicks" -> "select count(*) from affiliate_clicks c join affiliate_participations p on p.id=c.participation_id where p.campaign_id=?";
            case "affiliate_commissions" -> "select count(*) from affiliate_commissions c join affiliate_clicks cl on cl.id=c.click_id join affiliate_participations p on p.id=cl.participation_id where p.campaign_id=?";
            default -> throw new IllegalArgumentException("Unsupported test table");
        };
        return jdbc.queryForObject(query,Integer.class,campaignId);
    }
    private void stopped(Campaign campaign) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(jdbc.queryForObject("select status from campaigns where id=?",String.class,campaign.id())).isEqualTo("PAUSED");
            assertThat(jdbc.queryForObject("select count(*) from affiliate_participations where campaign_id=? and active=true",Integer.class,campaign.id())).isZero();
        });
    }

    @Test void completeSaleRefusalAndPaginatedDashboardsMatchTheBrief() throws Exception {
        Actor owner=actor("advertiser",true),publisher=actor("publisher",true);
        Campaign campaign=campaign(owner,PayoutModel.CPA_FIXED,"1000","50");
        JsonNode participation=join(publisher,campaign);String code=participation.get("code").asText();
        UUID first=click(code,"192.0.2.1");click(code,"192.0.2.1");UUID third=click(code,"192.0.2.2");
        Long approved=sale(owner,first,"CMD-1001"),refused=sale(owner,third,"CMD-1002");
        postback(owner,first,"CMD-1001","SALE",null).andExpect(status().isOk());
        assertThat(committed(campaign.id())).isEqualByComparingTo("100");
        decide(owner,approved,"validate",null).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("VALIDEE"));
        assertThat(committed(campaign.id())).isEqualByComparingTo("100");
        decide(owner,refused,"reject","{\"reason\":\"commande annulée\"}").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REFUSEE"));
        assertThat(committed(campaign.id())).isEqualByComparingTo("50");
        decide(owner,refused,"validate",null).andExpect(status().isConflict());
        decide(owner,approved,"reject","{\"reason\":\"autre\"}").andExpect(status().isConflict());
        decide(owner,approved,"validate",null).andExpect(status().isConflict());
        JsonNode dashboard=body(mvc.perform(get("/api/v1/publishers/me/performances").header("Authorization","Bearer "+publisher.token())).andExpect(status().isOk()));
        JsonNode metrics=dashboard.get("content").get(0).get("metrics");
        assertThat(metrics.get("totalClicks").asInt()).isEqualTo(3);assertThat(metrics.get("nonBillableClicks").asInt()).isEqualTo(1);
        assertThat(metrics.get("conversions").asInt()).isEqualTo(2);assertThat(metrics.get("validatedEarnings").decimalValue()).isEqualByComparingTo("50");
        assertThat(metrics.get("rejectedAmount").decimalValue()).isEqualByComparingTo("50");
        JsonNode advertiser=body(mvc.perform(get("/api/v1/advertisers/me/campaigns/"+campaign.id()+"/performances")
                .header("Authorization","Bearer "+owner.token())).andExpect(status().isOk()));
        assertThat(advertiser.get("remainingBudget").decimalValue()).isEqualByComparingTo("950");
        mvc.perform(get("/api/v1/publishers/me/commissions?size=1").header("Authorization","Bearer "+publisher.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.numberOfElements").value(1)).andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get("/api/v1/publishers/me/commissions?status=REFUSEE").header("Authorization","Bearer "+publisher.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].rejectionReason").value("commande annulée"));
        assertThat(count("affiliate_commissions",campaign.id())).isEqualTo(2);
        assertThat(jdbc.queryForList("select ip_hash from affiliate_clicks where participation_id=?",String.class,participation.get("id").asLong()))
                .allSatisfy(hash -> assertThat(hash).matches("[0-9a-f]{64}"));
    }

    @Test void rolesOwnershipAndMissingReasonProtectPendingCommission() throws Exception {
        Actor owner=actor("advertiser",true),other=actor("advertiser",true),publisher=actor("publisher",true),otherPublisher=actor("publisher",true);
        Campaign campaign=campaign(owner,PayoutModel.CPA_FIXED,"1000","50");String code=join(publisher,campaign).get("code").asText();
        Long commission=sale(owner,click(code,"192.0.2.1"),"CMD-SECURITY");
        mvc.perform(patch("/api/v1/commissions/"+commission+"/validate")).andExpect(status().isUnauthorized());
        decide(publisher,commission,"validate",null).andExpect(status().isForbidden());
        decide(other,commission,"reject","{\"reason\":\"annulée\"}").andExpect(status().isForbidden());
        decide(owner,commission,"reject","{}").andExpect(status().isBadRequest());
        decide(owner,commission,"reject","{\"reason\":\"   \"}").andExpect(status().isBadRequest());
        decide(owner,999999999L,"validate",null).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("select status from affiliate_commissions where id=?",String.class,commission)).isEqualTo("EN_ATTENTE");
        mvc.perform(get("/api/v1/advertisers/me/campaigns/"+campaign.id()+"/performances").header("Authorization","Bearer "+publisher.token())).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/advertisers/me/campaigns/"+campaign.id()+"/performances").header("Authorization","Bearer "+other.token())).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/advertisers/me/campaigns/"+campaign.id()+"/commissions").header("Authorization","Bearer "+other.token())).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/publishers/me/commissions").header("Authorization","Bearer "+otherPublisher.token())).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test void eligibilityAndParticipationUniquenessAreEnforced() throws Exception {
        Actor owner=actor("advertiser",true),pending=actor("publisher",false),publisher=actor("publisher",true);
        Campaign campaign=campaign(owner,PayoutModel.CPA_FIXED,"1000","50");
        mvc.perform(post("/api/v1/campaigns/"+campaign.id()+"/participations").header("Authorization","Bearer "+pending.token())).andExpect(status().isConflict());
        mvc.perform(post("/api/v1/campaigns/"+campaign.id()+"/participations").header("Authorization","Bearer "+owner.token())).andExpect(status().isForbidden());
        join(publisher,campaign);
        mvc.perform(post("/api/v1/campaigns/"+campaign.id()+"/participations").header("Authorization","Bearer "+publisher.token())).andExpect(status().isConflict());
        changeCampaign(owner,campaign.id(),"PAUSED");
        Actor another=actor("publisher",true);
        mvc.perform(post("/api/v1/campaigns/"+campaign.id()+"/participations").header("Authorization","Bearer "+another.token())).andExpect(status().isConflict());
    }

    @Test void postbackRejectsUnknownForeignExpiredAndIncompatibleClicks() throws Exception {
        Actor owner=actor("advertiser",true),other=actor("advertiser",true),publisher=actor("publisher",true);
        Campaign campaign=campaign(owner,PayoutModel.CPA_FIXED,"1000","50");UUID click=click(join(publisher,campaign).get("code").asText(),"192.0.2.1");
        postback(owner,UUID.randomUUID(),"UNKNOWN","SALE",null).andExpect(status().isNotFound());
        postback(other,click,"FOREIGN","SALE",null).andExpect(status().isForbidden());
        postback(owner,click,"WRONG-TYPE","SIGNUP",null).andExpect(status().isConflict());
        postback(publisher,click,"WRONG-ROLE","SALE",null).andExpect(status().isForbidden());
        jdbc.update("update affiliate_clicks set created_at=? where id=?",OffsetDateTime.now(ZoneOffset.UTC).minusDays(31),click);
        postback(owner,click,"EXPIRED","SALE",null).andExpect(status().isConflict());
        assertThat(count("affiliate_commissions",campaign.id())).isZero();
    }

    @Test void cpcBudgetEventPausesCampaignAndDisablesItsLinks() throws Exception {
        Actor owner=actor("advertiser",true),publisher=actor("publisher",true);
        Campaign campaign=campaign(owner,PayoutModel.CPC,"1000","400");String code=join(publisher,campaign).get("code").asText();
        click(code,"192.0.2.1");click(code,"192.0.2.1");
        assertThat(count("affiliate_commissions",campaign.id())).isEqualTo(1);
        click(code,"192.0.2.2");stopped(campaign);
        assertThat(committed(campaign.id())).isEqualByComparingTo("800");
        mvc.perform(get("/r/"+code).with(r -> {r.setRemoteAddr("192.0.2.3");return r;})).andExpect(status().isNotFound());
        assertThat(count("affiliate_clicks",campaign.id())).isEqualTo(3);
        assertThat(count("affiliate_commissions",campaign.id())).isEqualTo(2);
    }

    @Test void refusalLeavesHistoricalCommissionsVisibleAfterAdvertiserSuspension() throws Exception {
        Actor owner=actor("advertiser",true),publisher=actor("publisher",true);
        Campaign campaign=campaign(owner,PayoutModel.CPA_FIXED,"1000","50");String code=join(publisher,campaign).get("code").asText();
        Long id=sale(owner,click(code,"192.0.2.1"),"PAST-SALE");decide(owner,id,"validate",null).andExpect(status().isOk());
        profile(owner.profileId(),"SUSPENDED");stopped(campaign);
        mvc.perform(get("/r/"+code)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/publishers/me/commissions").header("Authorization","Bearer "+publisher.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(id.intValue())).andExpect(jsonPath("$.content[0].status").value("VALIDEE"));
        assertThat(committed(campaign.id())).isEqualByComparingTo("50");
    }

    @ParameterizedTest @ValueSource(strings={"PAUSED","ENDED"})
    void manualStopInvalidatesParticipations(String state) throws Exception {
        Actor owner=actor("advertiser",true),publisher=actor("publisher",true);
        Campaign campaign=campaign(owner,PayoutModel.CPA_FIXED,"1000","50");String code=join(publisher,campaign).get("code").asText();
        changeCampaign(owner,campaign.id(),state);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbc.queryForObject("select count(*) from affiliate_participations where campaign_id=? and active=true",Integer.class,campaign.id())).isZero());
        mvc.perform(get("/r/"+code)).andExpect(status().isNotFound());
    }

    @Test void activatingAnotherCampaignAlsoInvalidatesTheOldCampaignLinks() throws Exception {
        Actor owner=actor("advertiser",true),publisher=actor("publisher",true);
        Campaign first=campaign(owner,PayoutModel.CPA_FIXED,"1000","50");String code=join(publisher,first).get("code").asText();
        campaignForOffer(owner,first.offerId(),PayoutModel.CPA_FIXED,"1000","50");stopped(first);
        mvc.perform(get("/r/"+code)).andExpect(status().isNotFound());
    }

    @Test void twoSimultaneousSalesCannotExceedLastFiftyMad() throws Exception {
        Actor owner=actor("advertiser",true),publisher=actor("publisher",true);
        Campaign campaign=campaign(owner,PayoutModel.CPA_FIXED,"1000","50");UUID click=click(join(publisher,campaign).get("code").asText(),"192.0.2.1");
        for(int i=1;i<=19;i++)sale(owner,click,"FILL-"+i);
        assertThat(committed(campaign.id())).isEqualByComparingTo("950");
        List<Integer> statuses=parallel(() -> postback(owner,click,"RACE-A","SALE",null).andReturn().getResponse().getStatus(),
                () -> postback(owner,click,"RACE-B","SALE",null).andReturn().getResponse().getStatus());
        assertThat(statuses).containsExactlyInAnyOrder(201,409);
        assertThat(committed(campaign.id())).isEqualByComparingTo("1000");
        assertThat(count("affiliate_commissions",campaign.id())).isEqualTo(20);
    }

    @Test void concurrentDuplicateCreatesOnlyOneConversionAndOneCommission() throws Exception {
        Actor owner=actor("advertiser",true),publisher=actor("publisher",true);
        Campaign campaign=campaign(owner,PayoutModel.CPA_FIXED,"1000","50");UUID click=click(join(publisher,campaign).get("code").asText(),"192.0.2.1");
        List<Integer> statuses=parallel(() -> postback(owner,click,"SAME-ORDER","SALE",null).andReturn().getResponse().getStatus(),
                () -> postback(owner,click,"SAME-ORDER","SALE",null).andReturn().getResponse().getStatus());
        assertThat(statuses).containsExactlyInAnyOrder(201,200);
        assertThat(count("affiliate_commissions",campaign.id())).isEqualTo(1);
        assertThat(committed(campaign.id())).isEqualByComparingTo("50");
    }

    @ParameterizedTest @EnumSource(value=PayoutModel.class,names={"CPL","CPA_PERCENT"})
    void otherPayoutModelsCreateExpectedCommission(PayoutModel model) throws Exception {
        Actor owner=actor("advertiser",true),publisher=actor("publisher",true);
        Campaign campaign=campaign(owner,model,"1000",model==PayoutModel.CPL?"20":"10");
        UUID click=click(join(publisher,campaign).get("code").asText(),"192.0.2.1");
        postback(owner,click,"OTHER-MODEL",model==PayoutModel.CPL?"SIGNUP":"SALE",model==PayoutModel.CPL?null:new BigDecimal("123.45")).andExpect(status().isCreated());
        assertThat(committed(campaign.id())).isEqualByComparingTo(model==PayoutModel.CPL?"20":"12.35");
    }

    @Test void unfundedClickRollsBackClickAndCommissionTogether() throws Exception {
        Actor owner=actor("advertiser",true),publisher=actor("publisher",true);
        Campaign campaign=campaign(owner,PayoutModel.CPC,"100","400");String code=join(publisher,campaign).get("code").asText();
        mvc.perform(get("/r/"+code)).andExpect(status().isNotFound());
        assertThat(count("affiliate_clicks",campaign.id())).isZero();assertThat(count("affiliate_commissions",campaign.id())).isZero();
    }

    private List<Integer> parallel(Callable<Integer> first,Callable<Integer> second) throws Exception {
        ExecutorService executor=Executors.newFixedThreadPool(2);
        CountDownLatch ready=new CountDownLatch(2),start=new CountDownLatch(1);
        try {
            List<Future<Integer>> futures=new ArrayList<>();
            for(Callable<Integer> action:List.of(first,second))futures.add(executor.submit(() -> {ready.countDown();if(!start.await(10,TimeUnit.SECONDS))throw new IllegalStateException("Start timeout");return action.call();}));
            assertThat(ready.await(10,TimeUnit.SECONDS)).isTrue();start.countDown();
            return List.of(futures.get(0).get(30,TimeUnit.SECONDS),futures.get(1).get(30,TimeUnit.SECONDS));
        }finally {executor.shutdownNow();}
    }
}
